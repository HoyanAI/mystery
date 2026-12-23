import request from '@/utils/request'

const PART_TIMEOUT_MS = 120000

export interface InitResult {
  attachmentId: number | string
  partSize: number
  partCount: number
}

export interface AttachmentStatus {
  status: string
  uploadedParts: number[]
  partSize: number
  partCount: number
}

export function initAttachment(data: {
  versionId?: number | string
  taskId: number | string
  questionKey: string
  fileName: string
  fileSize: number
  contentType: string
}) {
  return request({ url: '/gs/m/attachments/init', method: 'post', data, headers: { repeatSubmit: false } })
}

export function getAttachment(id: number | string) {
  return request({ url: `/gs/m/attachments/${id}`, method: 'get' })
}

export function partUrls(id: number | string, partNumbers: number[]) {
  return request({ url: `/gs/m/attachments/${id}/part-urls`, method: 'post', data: { partNumbers }, headers: { repeatSubmit: false } })
}

export function completeAttachment(id: number | string, parts: { partNumber: number; etag: string }[]) {
  return request({ url: `/gs/m/attachments/${id}/complete`, method: 'post', data: { parts }, headers: { repeatSubmit: false } })
}

export function deleteAttachment(id: number | string) {
  return request({ url: `/gs/m/attachments/${id}`, method: 'delete' })
}

/**
 * 上传一个分片，返回 etag。
 * 以 / 开头（开发环境本地存储）：走请求封装带令牌，etag 取响应 data.etag；
 * 绝对地址（S3）：fetch 直接 PUT，不带令牌，etag 取响应头 ETag。
 */
export async function putPart(url: string, body: Blob, signal?: AbortSignal): Promise<string> {
  if (url.startsWith('/')) {
    const res = await request({
      url,
      method: 'put',
      data: body,
      headers: { 'Content-Type': 'application/octet-stream', repeatSubmit: false },
      timeout: 300000,
      signal
    } as any)
    const etag = res?.data?.etag ?? res?.data?.eTag
    if (!etag) throw new Error('上传响应缺少 etag')
    return String(etag)
  }
  // 单片 120 秒超时，与暂停信号合并（不用 AbortSignal.any，微信内置浏览器可能没有）
  const ctrl = new AbortController()
  let timedOut = false
  const timer = setTimeout(() => { timedOut = true; ctrl.abort() }, PART_TIMEOUT_MS)
  const onAbort = () => ctrl.abort()
  if (signal?.aborted) ctrl.abort()
  else signal?.addEventListener('abort', onAbort, { once: true })
  try {
    const resp = await fetch(url, { method: 'PUT', body, signal: ctrl.signal })
    if (!resp.ok) throw new Error(`分片上传失败（${resp.status}）`)
    const etag = resp.headers.get('ETag')
    if (!etag) throw new Error('上传响应缺少 ETag（对象存储需放行 ExposeHeaders: ETag）')
    return etag
  } catch (e) {
    // 超时当网络错误处理，由调用方退避重试；用户暂停保持 AbortError
    if (timedOut && !signal?.aborted) throw new Error('分片上传超时')
    throw e
  } finally {
    clearTimeout(timer)
    signal?.removeEventListener('abort', onAbort)
  }
}

/** 预览统一走带令牌的内容接口，不能把业务错误的 JSON 当作媒体展示。 */
export async function fetchBlob(url: string, signal: AbortSignal): Promise<Blob> {
  const blob = await request({ url, method: 'get', responseType: 'blob', timeout: 300000, signal, silent: true } as any) as Blob
  if (blob.type.includes('json')) throw new Error('附件暂不可访问，请返回任务核对状态')
  return blob
}
