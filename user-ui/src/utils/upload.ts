// 附件上传的纯函数：分片切分、指纹、缩放尺寸、格式校验。不依赖浏览器对象，Node 测试直接加载。

export const MAX_FILE_SIZE = 2 * 1024 * 1024 * 1024
export const MAX_LONG_EDGE = 1280
export const MAX_SHORT_EDGE = 720

export interface PartRange {
  partNumber: number
  start: number
  /** 不含 */
  end: number
}

/** 按分片大小切分，分片号从 1 开始；最后一片可能不足 partSize */
export function splitParts(size: number, partSize: number): PartRange[] {
  if (!(size > 0) || !(partSize > 0)) return []
  const parts: PartRange[] = []
  for (let start = 0, n = 1; start < size; start += partSize, n++) {
    parts.push({ partNumber: n, start, end: Math.min(start + partSize, size) })
  }
  return parts
}

/** 还没传完的分片号（升序） */
export function missingParts(partCount: number, uploaded: number[]): number[] {
  const done = new Set(uploaded)
  const r: number[] = []
  for (let n = 1; n <= partCount; n++) if (!done.has(n)) r.push(n)
  return r
}

/** 文件指纹：文件名 + 大小 + 修改时间 + 题目 */
export function fingerprint(f: { name: string; size: number; lastModified: number }, questionKey: string): string {
  return `${f.name}|${f.size}|${f.lastModified}|${questionKey}`
}

/** 缩放到 720P：长边不超过 1280，短边不超过 720，不放大 */
export function fitWithin(width: number, height: number): { width: number; height: number; scale: number } {
  const long = Math.max(width, height)
  const short = Math.min(width, height)
  const scale = Math.min(1, MAX_LONG_EDGE / long, MAX_SHORT_EDGE / short)
  if (scale >= 1) return { width, height, scale: 1 }
  return { width: Math.max(1, Math.round(width * scale)), height: Math.max(1, Math.round(height * scale)), scale }
}

/** 按扩展名清单（小写、不带点）校验；清单为空表示题目格式设置有误，一律不通过 */
export function matchesAccept(f: { name: string }, accept: string[] | null | undefined): boolean {
  const list = (accept || []).map(s => s.trim().toLowerCase().replace(/^\./, '')).filter(Boolean)
  if (list.length === 0) return false
  const dot = f.name.lastIndexOf('.')
  if (dot < 0) return false
  return list.includes(f.name.slice(dot + 1).toLowerCase())
}

/** 是否做 720P 压缩：仅图片题，且允许 jpg/jpeg（压缩后统一输出 JPEG） */
export function shouldCompress(kind: string, accept: string[] | null | undefined): boolean {
  if (kind !== 'image') return false
  const list = (accept || []).map(s => s.toLowerCase().replace(/^\./, ''))
  return list.includes('jpg') || list.includes('jpeg')
}

/** input 的 accept 属性：扩展名加点 */
export function acceptAttr(accept: string[] | null | undefined): string {
  return (accept || []).map(s => '.' + s.replace(/^\./, '')).join(',')
}

/** 重试等待毫秒：指数退避，封顶 8 秒 */
export function backoffMs(attempt: number): number {
  return Math.min(8000, 500 * 2 ** attempt)
}

const EXT_TYPES: Record<string, string> = {
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  png: 'image/png',
  mp3: 'audio/mpeg',
  wav: 'audio/wav',
  aac: 'audio/aac',
  mp4: 'video/mp4',
  pdf: 'application/pdf'
}

/** 文件类型：浏览器给了就用；为空（部分手机、微信）按扩展名映射，仍不认识用 octet-stream */
export function guessContentType(f: { name: string; type?: string }): string {
  if (f.type) return f.type
  const dot = f.name.lastIndexOf('.')
  const ext = dot >= 0 ? f.name.slice(dot + 1).toLowerCase() : ''
  return EXT_TYPES[ext] || 'application/octet-stream'
}

/** 续传记录是否还能用：uploading 续传；merging 直接再 complete；saved 已完成；其他（cleared 等）作废重新 init */
export function resumeAction(status: string | null | undefined): 'resume' | 'complete' | 'done' | 'restart' {
  switch (status) {
    case 'uploading': return 'resume'
    case 'merging': return 'complete'
    case 'saved': return 'done'
    default: return 'restart'
  }
}

/** 续传记录与本次文件是否对得上（实际上传字节数相同） */
export function recordUsable(rec: { fileSize: number } | null | undefined, size: number): boolean {
  return !!rec && rec.fileSize === size
}
