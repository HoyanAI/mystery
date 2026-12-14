// 上传断点记录：按任务把“指纹 → 附件编号、大小、已传分片的 etag”存在 localStorage，读写都 try/catch。

export interface UploadRecord {
  attachmentId: string
  /** 实际上传的字节数（压缩后），大小不同说明不是同一份内容，不能续传 */
  fileSize: number
  etags: Record<string, string>
}

const key = (taskId: string | number) => `gs:upload:${taskId}`

function read(taskId: string | number): Record<string, UploadRecord> {
  try {
    const raw = localStorage.getItem(key(taskId))
    const p = raw ? JSON.parse(raw) : {}
    return p && typeof p === 'object' ? p : {}
  } catch {
    return {}
  }
}

function write(taskId: string | number, all: Record<string, UploadRecord>) {
  try {
    if (Object.keys(all).length === 0) localStorage.removeItem(key(taskId))
    else localStorage.setItem(key(taskId), JSON.stringify(all))
  } catch {
    // 存储不可用时只能在本次页面内续传
  }
}

export function getRecord(taskId: string | number, fp: string): UploadRecord | null {
  return read(taskId)[fp] || null
}

export function putRecord(taskId: string | number, fp: string, rec: UploadRecord) {
  const all = read(taskId)
  all[fp] = rec
  write(taskId, all)
}

export function removeRecord(taskId: string | number, fp: string) {
  const all = read(taskId)
  delete all[fp]
  write(taskId, all)
}
