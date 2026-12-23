import request from '@/utils/request'

export interface DictationVo {
  dictationId: number | string
  questionKey: string
  /** transcribing | done | failed */
  status: string
  transcript?: string | null
  organized?: string | null
  error?: string | null
  durationSec?: number
  createTime?: string
}

/** 上传录音。服务未开通时业务码非 200，由调用方自行提示，所以静默 */
export function createDictation(data: { taskId: number | string; versionId?: number | string; questionKey: string; durationSec: number; file: Blob; fileName: string }) {
  const fd = new FormData()
  fd.append('taskId', String(data.taskId))
  if (data.versionId != null) fd.append('versionId', String(data.versionId))
  fd.append('questionKey', data.questionKey)
  fd.append('durationSec', String(data.durationSec))
  fd.append('file', data.file, data.fileName)
  return request({ url: '/gs/m/dictations', method: 'post', data: fd, timeout: 120000, headers: { repeatSubmit: false }, silent: true } as any)
}

export function getDictation(id: number | string) {
  return request({ url: `/gs/m/dictations/${id}`, method: 'get', silent: true } as any)
}

export function listDictations(taskId: number | string, questionKey: string) {
  return request({ url: '/gs/m/dictations', method: 'get', params: { taskId, questionKey }, silent: true } as any)
}

export function organizeDictation(id: number | string, transcript?: string) {
  return request({
    url: `/gs/m/dictations/${id}/organize`,
    method: 'post',
    data: transcript === undefined ? {} : { transcript },
    timeout: 60000,
    headers: { repeatSubmit: false },
    silent: true
  } as any)
}
