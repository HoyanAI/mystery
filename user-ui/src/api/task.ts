import request from '@/utils/request'

export type VisitorStatus = 'ready' | 'doing' | 'returned' | 'submitted'

export interface TaskVo {
  taskId: number | string
  /** 已放行的任务没有 */
  roundId?: number | string
  tenantName?: string
  roundName?: string
  storeName: string
  storeCode?: string
  city?: string
  address?: string
  finalPrice: string
  startDate: string
  endDate: string
  status: string
  visitorStatus: VisitorStatus
  returnReason?: string
  submitCount?: number
}

export interface AttachmentSetting {
  kind: 'image' | 'audio' | 'video' | 'document'
  /** 小写扩展名，不带点 */
  accept: string[]
  maxCount: number
}

export interface QuestionMeta {
  questionKey: string
  moduleKey: string
  title: string
  kind: string
  required: boolean
  jumps?: Record<string, string> | null
  options?: { label: string; value: string | number }[]
  maxRating?: number
  attachment?: AttachmentSetting | null
  /** 开放题可口述转写 */
  transcribe?: boolean
}

export interface ModuleMeta {
  moduleKey: string
  title: string
  questionKeys: string[]
}

export interface QuestionnaireVo {
  versionId: number | string
  /** 已交卷时不下发题目 */
  readonly?: boolean
  /** 本次作答或补正的题数，随确认后的跳题结果更新 */
  totalCount: number
  completedCount: number
  finished: boolean
  renderSchema: any[]
  modules: ModuleMeta[]
  questions: QuestionMeta[]
}

export interface AttachmentVo {
  attachmentId: number | string
  fileName: string
  fileSize: number
  contentType: string
  status: string
  previewUrl?: string
}

export interface UploadingVo {
  attachmentId: number | string
  fileName: string
  fileSize: number
  contentType: string
  uploadedParts: number
  partCount: number
}

export interface SheetVo {
  sheetId: number | string
  status: string
  submitCount: number
  returnReason?: string
  currentModule?: string | null
  answers: Record<string, { value: unknown; clientTime: number }>
  attachments: Record<string, AttachmentVo[]>
  /** 未完成的上传，不计入已上传 */
  uploading?: Record<string, UploadingVo[]>
}

export function listTasks(visitorStatus?: VisitorStatus) {
  return request({ url: '/gs/m/tasks', method: 'get', params: visitorStatus ? { status: visitorStatus } : {} })
}

export function getTask(taskId: number | string, silent = false) {
  return request({ url: `/gs/m/tasks/${taskId}`, method: 'get', silent } as any)
}

export function getQuestionnaire(taskId: number | string) {
  return request({ url: `/gs/m/tasks/${taskId}/questionnaire`, method: 'get', silent: true } as any)
}

export function getSheet(taskId: number | string, silent = false) {
  return request({ url: `/gs/m/tasks/${taskId}/sheet`, method: 'get', silent } as any)
}

export function saveAnswers(
  taskId: number | string,
  data: { versionId?: number | string; items: { questionKey: string; value: unknown; clientTime: number }[]; currentModule: string | null }
) {
  return request({ url: `/gs/m/tasks/${taskId}/answers`, method: 'put', data, headers: { repeatSubmit: false }, silent: true } as any)
}

/** 确认当前题。成功后重新读取服务端进度，客户端不推算跳题路径。 */
export function advanceQuestion(taskId: string | number, versionId: string | number, questionKey: string) {
  return request({
    url: `/gs/m/tasks/${taskId}/advance`, method: 'post', params: { versionId, questionKey },
    headers: { repeatSubmit: false }, silent: true
  } as any)
}

export function submitTask(taskId: number | string, versionId?: number | string) {
  return request({ url: `/gs/m/tasks/${taskId}/submit`, method: 'post', params: { versionId }, headers: { repeatSubmit: false }, silent: true } as any)
}
