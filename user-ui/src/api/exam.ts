import request from '@/utils/request'

/** target：'global' 是通识考试，其余是轮次编号 */
export type ExamTarget = string | number

export type ExamState = 'todo' | 'doing' | 'failed' | 'exhausted' | 'passed' | 'reusable'
export type ExamQuestionKind = 'single' | 'multi' | 'judge'

export interface ExamMaterialVo {
  materialId: number | string
  title: string
  kind: 'pdf' | 'video'
  fileSize: number
  viewed: boolean
}

export interface ExamVo {
  target: string
  paperName: string
  tenantName?: string
  roundName?: string
  state: ExamState
  questionCount: number
  /** 及格百分比，100 表示全部答对 */
  passRate: number
  /** 0 表示不限次数 */
  maxAttempts: number
  usedAttempts: number
  /** 列表接口不含材料 */
  materials?: ExamMaterialVo[]
  /** 考试中的那一次 */
  attemptId?: number | string
  /** 最近一次的结果 */
  lastAttemptId?: number | string
}

export interface ExamOption {
  value: string
  label: string
}

/** 作答时下发的题目，不含答案 */
export interface ExamQuestion {
  key: string
  kind: ExamQuestionKind
  title: string
  options: ExamOption[]
}

export interface ExamAttemptVo {
  attemptId: number | string
  target: string
  paperName: string
  attemptNo: number
  questions: ExamQuestion[]
}

export interface ExamReviewItem {
  no: number
  kind: ExamQuestionKind
  title: string
  options: ExamOption[]
  answer: string[]
  chosen: string[]
  analysis?: string
}

export interface ExamResultVo {
  attemptId: number | string
  target: string
  attemptNo: number
  score: number
  totalScore: number
  passRate: number
  passed: boolean
  submitTime?: string
  wrong: { no: number; title: string }[]
  /** 仅通过后下发 */
  review?: ExamReviewItem[]
}

/** 我的考试列表（不含材料） */
export function listExams(silent = false) {
  return request({ url: '/gs/m/exams', method: 'get', silent } as any)
}

export function getExam(target: ExamTarget, silent = false) {
  return request({ url: `/gs/m/exams/${target}`, method: 'get', silent } as any)
}

/** 获取材料地址。http 开头直接用，否则带令牌取 blob */
export function openMaterial(target: ExamTarget, materialId: number | string) {
  return request({
    url: `/gs/m/exams/${target}/materials/${materialId}/open`,
    method: 'post',
    headers: { repeatSubmit: false },
    silent: true
  } as any)
}

/** PDF 首屏真实显示或视频首帧可播放后确认查看 */
export function confirmMaterialViewed(target: ExamTarget, materialId: number | string) {
  return request({
    url: `/gs/m/exams/${target}/materials/${materialId}/viewed`,
    method: 'post',
    headers: { repeatSubmit: false },
    silent: true
  } as any)
}

export function startExam(target: ExamTarget) {
  return request({ url: `/gs/m/exams/${target}/start`, method: 'post', headers: { repeatSubmit: false }, silent: true } as any)
}

/** 刷新后继续作答 */
export function getAttempt(attemptId: number | string) {
  return request({ url: `/gs/m/exams/attempts/${attemptId}`, method: 'get', silent: true } as any)
}

/** 交卷。重复交卷后端返回第一次的结果，可以放心重试 */
export function submitAttempt(attemptId: number | string, answers: Record<string, string[]>) {
  return request({
    url: `/gs/m/exams/attempts/${attemptId}/submit`,
    method: 'post',
    data: { answers },
    headers: { repeatSubmit: false },
    silent: true
  } as any)
}

export function getAttemptResult(attemptId: number | string, silent = true) {
  return request({ url: `/gs/m/exams/attempts/${attemptId}/result`, method: 'get', silent } as any)
}

/** 领取免考资格 */
export function claimExam(target: ExamTarget) {
  return request({ url: `/gs/m/exams/${target}/claim`, method: 'post', headers: { repeatSubmit: false }, silent: true } as any)
}
