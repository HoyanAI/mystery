import { afterEach, describe, expect, it, vi } from 'vitest';

vi.mock('@/utils/request', () => ({ default: vi.fn() }));
vi.mock('@/api/gs/exam', () => ({ initExamMaterial: vi.fn(), getExamPartUrls: vi.fn(), completeExamMaterial: vi.fn() }));

import request from '@/utils/request';
import { checkMaterialFile, putPart, runPool, splitParts, withRetry } from '../materialUpload';

afterEach(() => {
  vi.unstubAllGlobals();
  vi.mocked(request).mockReset();
});

describe('splitParts', () => {
  it('按分片大小切分，最后一片取余数', () => {
    expect(splitParts(20, 8)).toEqual([
      { partNumber: 1, start: 0, end: 8 },
      { partNumber: 2, start: 8, end: 16 },
      { partNumber: 3, start: 16, end: 20 }
    ]);
  });
  it('刚好整除时不多出空片', () => {
    expect(splitParts(16, 8)).toHaveLength(2);
  });
  it('空文件或非法分片大小没有分片', () => {
    expect(splitParts(0, 8)).toEqual([]);
    expect(splitParts(8, 0)).toEqual([]);
  });
});

describe('checkMaterialFile', () => {
  it('PDF 和 MP4 通过，按类型限制大小', () => {
    expect(checkMaterialFile({ name: 'a.PDF', size: 10 })).toEqual({ kind: 'pdf' });
    expect(checkMaterialFile({ name: 'a.mp4', size: 10 })).toEqual({ kind: 'video' });
    expect(checkMaterialFile({ name: 'a.pdf', size: 101 * 1024 * 1024 })).toHaveProperty('error');
    expect(checkMaterialFile({ name: 'a.mp4', size: 2 * 1024 * 1024 * 1024 })).toHaveProperty('error');
  });
  it('其他格式和空文件被拒绝', () => {
    expect(checkMaterialFile({ name: 'a.doc', size: 10 })).toHaveProperty('error');
    expect(checkMaterialFile({ name: 'a.pdf', size: 0 })).toHaveProperty('error');
  });
});

describe('runPool', () => {
  it('同时进行的数量不超过并发上限，且全部执行', async () => {
    let running = 0;
    let peak = 0;
    const done: number[] = [];
    await runPool([1, 2, 3, 4, 5, 6, 7], 3, async (n) => {
      running++;
      peak = Math.max(peak, running);
      await new Promise((r) => setTimeout(r, 5));
      running--;
      done.push(n);
    });
    expect(peak).toBe(3);
    expect(done.sort()).toEqual([1, 2, 3, 4, 5, 6, 7]);
  });
  it('有一片最终失败就抛出，且不再派发新的', async () => {
    const started: number[] = [];
    await expect(runPool([1, 2, 3, 4, 5], 1, async (n) => {
      started.push(n);
      if (n === 2) throw new Error('boom');
    })).rejects.toThrow('boom');
    expect(started).toEqual([1, 2]);
  });
});

describe('withRetry', () => {
  it('失败后重试直到成功', async () => {
    const fn = vi.fn().mockRejectedValueOnce(new Error('x')).mockRejectedValueOnce(new Error('x')).mockResolvedValue('ok');
    await expect(withRetry(fn, 3)).resolves.toBe('ok');
    expect(fn).toHaveBeenCalledTimes(3);
  });
  it('次数用完抛出最后的错误：首次加重试次数', async () => {
    const fn = vi.fn().mockRejectedValue(new Error('x'));
    await expect(withRetry(fn, 2)).rejects.toThrow('x');
    expect(fn).toHaveBeenCalledTimes(3);
  });
  it('已中止时不再重试', async () => {
    const fn = vi.fn().mockRejectedValue(new Error('x'));
    await expect(withRetry(fn, 5, () => true)).rejects.toThrow('x');
    expect(fn).toHaveBeenCalledTimes(1);
  });
});

describe('putPart', () => {
  it('http 地址用裸请求，不带任何自定义头和令牌', async () => {
    const fetchMock = vi.fn().mockResolvedValue({ ok: true });
    vi.stubGlobal('fetch', fetchMock);
    const body = new Blob(['abc']);
    await putPart('https://oss.example.com/part?sig=1', body);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('https://oss.example.com/part?sig=1');
    expect(init.method).toBe('PUT');
    expect(init.body).toBe(body);
    expect(init.headers).toBeUndefined();
    expect(request).not.toHaveBeenCalled();
  });
  it('http 地址返回错误状态时抛出', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 403 }));
    await expect(putPart('http://x/y', new Blob(['a']))).rejects.toThrow('403');
  });
  it('相对地址走带令牌的请求，类型为 octet-stream', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    vi.mocked(request).mockResolvedValue({});
    const body = new Blob(['abc']);
    await putPart('/gs/exam/project/materials/1/parts/2', body);
    expect(fetchMock).not.toHaveBeenCalled();
    const arg = vi.mocked(request).mock.calls[0][0] as any;
    expect(arg.url).toBe('/gs/exam/project/materials/1/parts/2');
    expect(arg.method).toBe('put');
    expect(arg.data).toBe(body);
    expect(arg.headers['Content-Type']).toBe('application/octet-stream');
  });
});
