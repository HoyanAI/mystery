import type { ExamMaterialVO, ExamPartUrl, ExamScope } from '@/api/gs/exam/types';
import { completeExamMaterial, getExamPartUrls, initExamMaterial } from '@/api/gs/exam';
import request from '@/utils/request';

export const UPLOAD_CONCURRENCY = 3;
export const PART_RETRIES = 3;
export const MAX_PDF_SIZE = 100 * 1024 * 1024;
export const MAX_VIDEO_SIZE = 1024 * 1024 * 1024;

/** 按约定的分片大小切分，分片号从 1 开始，end 不含 */
export function splitParts(fileSize: number, partSize: number): { partNumber: number; start: number; end: number }[] {
  const parts: { partNumber: number; start: number; end: number }[] = [];
  if (fileSize <= 0 || partSize <= 0) return parts;
  for (let start = 0, n = 1; start < fileSize; start += partSize, n++) {
    parts.push({ partNumber: n, start, end: Math.min(start + partSize, fileSize) });
  }
  return parts;
}

/** 选文件时的前置检查，通过返回材料类型，否则返回原因 */
export function checkMaterialFile(file: { name: string; size: number }): { kind: 'pdf' | 'video' } | { error: string } {
  const name = file.name.toLowerCase();
  if (file.size <= 0) return { error: '文件是空的' };
  if (name.endsWith('.pdf')) return file.size > MAX_PDF_SIZE ? { error: 'PDF 不能超过 100MB' } : { kind: 'pdf' };
  if (name.endsWith('.mp4')) return file.size > MAX_VIDEO_SIZE ? { error: '视频不能超过 1GB' } : { kind: 'video' };
  return { error: '只支持 PDF 和 MP4 视频' };
}

export const contentTypeOf = (kind: 'pdf' | 'video') => (kind === 'pdf' ? 'application/pdf' : 'video/mp4');

/** 小并发执行，任一任务最终失败就停止派发并抛出 */
export async function runPool<T>(items: T[], limit: number, worker: (item: T) => Promise<void>): Promise<void> {
  let next = 0;
  let failed: unknown;
  let hasFailed = false;
  const run = async () => {
    while (!hasFailed && next < items.length) {
      const item = items[next++];
      try {
        await worker(item);
      } catch (e) {
        if (!hasFailed) {
          hasFailed = true;
          failed = e;
        }
      }
    }
  };
  await Promise.all(Array.from({ length: Math.min(limit, items.length) }, run));
  if (hasFailed) throw failed;
}

/** 失败重试，次数用完抛出最后一次的错误；aborted 为真时不再重试 */
export async function withRetry<T>(fn: () => Promise<T>, retries: number, aborted?: () => boolean): Promise<T> {
  let lastError: unknown;
  for (let i = 0; i <= retries; i++) {
    try {
      return await fn();
    } catch (e) {
      lastError = e;
      if (aborted?.()) break;
    }
  }
  throw lastError;
}

/**
 * 传一个分片。http 开头是对象存储直传：用裸 fetch，不带令牌和自定义头；
 * 否则是服务内地址：用带令牌的请求，Content-Type 为 application/octet-stream
 */
export async function putPart(url: string, body: Blob, signal?: AbortSignal): Promise<void> {
  if (/^https?:\/\//i.test(url)) {
    const res = await fetch(url, { method: 'PUT', body, signal });
    if (!res.ok) throw new Error('分片上传失败（' + res.status + '）');
    return;
  }
  await request({
    url,
    method: 'put',
    data: body,
    headers: { 'Content-Type': 'application/octet-stream', repeatSubmit: false },
    timeout: 0,
    signal
  });
}

export interface UploadOptions {
  scope: ExamScope;
  paperId: number | string;
  file: File;
  kind: 'pdf' | 'video';
  title: string;
  /** 已传完的字节数 */
  onProgress?: (loaded: number, total: number) => void;
  signal?: AbortSignal;
}

/** 登记材料、分片直传、合并，返回已保存的材料 */
export async function uploadMaterial(opts: UploadOptions): Promise<ExamMaterialVO> {
  const { scope, paperId, file, signal } = opts;
  const { data: material } = await initExamMaterial(scope, paperId, {
    title: opts.title,
    fileName: file.name,
    contentType: contentTypeOf(opts.kind),
    fileSize: file.size
  });
  const parts = splitParts(file.size, material.partSize);
  let loaded = 0;
  await runPool(parts, UPLOAD_CONCURRENCY, async (part) => {
    await withRetry(async () => {
      // 每次重试重新取地址，避免地址过期
      const { data } = await getExamPartUrls(scope, material.materialId, [part.partNumber]);
      const target = (data as ExamPartUrl[]).find((u) => u.partNumber === part.partNumber);
      if (!target) throw new Error('没有取到上传地址');
      await putPart(target.url, file.slice(part.start, part.end), signal);
    }, PART_RETRIES, () => !!signal?.aborted);
    loaded += part.end - part.start;
    opts.onProgress?.(loaded, file.size);
  });
  const { data: saved } = await completeExamMaterial(scope, material.materialId);
  return saved;
}
