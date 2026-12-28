import type { ExamQuestion, ExamState, ExamVo } from '@/api/exam'

/** 考试状态文案，访问员看得懂的说法 */
export const examStateText: Record<ExamState, string> = {
  todo: '未考',
  doing: '考试中',
  failed: '未通过',
  exhausted: '次数用完',
  passed: '已通过',
  reusable: '可免考'
}

export function examStateTag(s: ExamState): 'primary' | 'warning' | 'danger' | 'success' {
  switch (s) {
    case 'passed': return 'success'
    case 'doing': return 'primary'
    case 'failed':
    case 'exhausted': return 'danger'
    default: return 'warning'
  }
}

/** 首页要提醒的状态：还没通过、需要访问员动手的 */
export function examNeedsAttention(s: ExamState): boolean {
  return s === 'todo' || s === 'doing' || s === 'failed' || s === 'exhausted' || s === 'reusable'
}

export function passRequirementText(passRate: number): string {
  return passRate >= 100 ? '全部答对' : `得分达到总分的 ${passRate}%`
}

export function attemptsText(max: number, used: number): string {
  return max > 0 ? `共 ${max} 次机会，已考 ${used} 次` : `不限次数，已考 ${used} 次`
}

export function viewedCount(exam: Pick<ExamVo, 'materials'>): { viewed: number; total: number } {
  const list = exam.materials || []
  return { viewed: list.filter(m => m.viewed).length, total: list.length }
}

export type ExamActionKind = 'start' | 'continue' | 'retry' | 'result' | 'claim' | 'verify'

export interface ExamAction {
  kind: ExamActionKind
  label: string
  disabled: boolean
}

export interface ExamActions {
  primary: ExamAction | null
  /** 次要入口，例如“查看上次结果” */
  secondary: ExamAction | null
  /** 按钮上方的说明，没有就是空串 */
  hint: string
}

/**
 * 详情页按钮判断。
 * needVerify：通识考试通过后是否还要去实名（未认证或被驳回）。
 * 开始、再考要求材料全部打开过；继续考试不再要求。
 */
export function examActions(exam: ExamVo, needVerify = false): ExamActions {
  const { viewed, total } = viewedCount(exam)
  const gated = viewed < total
  const gateHint = gated ? `请先打开全部培训材料（已看 ${viewed}/${total}）` : ''
  const hasLast = exam.lastAttemptId !== undefined && exam.lastAttemptId !== null && exam.lastAttemptId !== ''
  const last: ExamAction | null = hasLast ? { kind: 'result', label: '查看上次结果', disabled: false } : null
  switch (exam.state) {
    case 'todo':
      return { primary: { kind: 'start', label: '开始考试', disabled: gated }, secondary: null, hint: gateHint }
    case 'doing':
      return { primary: { kind: 'continue', label: '继续考试', disabled: false }, secondary: null, hint: '' }
    case 'failed':
      return { primary: { kind: 'retry', label: '再考一次', disabled: gated }, secondary: last, hint: gateHint }
    case 'exhausted':
      return { primary: null, secondary: last, hint: '考试次数已用完，请联系工作人员' }
    case 'reusable':
      return { primary: { kind: 'claim', label: '领取免考资格', disabled: false }, secondary: null, hint: '你已通过同类考试，可以直接领取资格' }
    case 'passed':
      if (exam.target === 'global' && needVerify) {
        return { primary: { kind: 'verify', label: '去实名认证', disabled: false }, secondary: hasLast ? { kind: 'result', label: '查看结果', disabled: false } : null, hint: '' }
      }
      return { primary: hasLast ? { kind: 'result', label: '查看结果', disabled: false } : null, secondary: null, hint: '' }
    default:
      return { primary: null, secondary: null, hint: '' }
  }
}

// ---------- 本地作答 ----------

export type ExamAnswers = Record<string, string[]>

type KV = Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>

function defaultStore(): KV | null {
  try {
    return globalThis.localStorage ?? null
  } catch {
    return null
  }
}

type VisitorId = string | number | null | undefined

function cacheKey(kind: 'answers' | 'paper', visitorId: VisitorId, attemptId: string | number) {
  if (visitorId === null || visitorId === undefined || String(visitorId) === '') return null
  return `exam-${kind}:visitor:${visitorId}:${attemptId}`
}

/** 请求未得到服务端响应时才允许使用离线缓存 */
export function isExamNetworkError(e: any) {
  return !e?.response && ['ERR_NETWORK', 'ECONNABORTED', 'ETIMEDOUT'].includes(e?.code)
}

/** 只保留题目里存在的题、选项里存在的值，并去重，防止旧数据或手改数据混入 */
export function sanitizeAnswers(questions: ExamQuestion[], raw: unknown): ExamAnswers {
  const out: ExamAnswers = {}
  if (!raw || typeof raw !== 'object') return out
  for (const q of questions) {
    const v = (raw as Record<string, unknown>)[q.key]
    if (!Array.isArray(v)) continue
    const values = new Set(q.options.map(o => o.value))
    const picked = [...new Set(v.filter((x): x is string => typeof x === 'string' && values.has(x)))]
    if (picked.length) out[q.key] = q.kind === 'multi' ? picked : picked.slice(0, 1)
  }
  return out
}

export function saveLocalAnswers(visitorId: VisitorId, attemptId: string | number, answers: ExamAnswers, store: KV | null = defaultStore()) {
  const key = cacheKey('answers', visitorId, attemptId)
  if (!key) return
  try {
    store?.setItem(key, JSON.stringify(answers))
  } catch {
    // 存储满或被禁用时，作答仍在内存里，不影响本次考试
  }
}

export function loadLocalAnswers(visitorId: VisitorId, attemptId: string | number, questions: ExamQuestion[], store: KV | null = defaultStore()): ExamAnswers {
  const key = cacheKey('answers', visitorId, attemptId)
  if (!key) return {}
  try {
    const text = store?.getItem(key)
    return text ? sanitizeAnswers(questions, JSON.parse(text)) : {}
  } catch {
    return {}
  }
}

/** 题目（不含答案）也存一份，断网重进时还能继续答 */
export function saveLocalPaper(visitorId: VisitorId, attemptId: string | number, paper: unknown, store: KV | null = defaultStore()) {
  const key = cacheKey('paper', visitorId, attemptId)
  if (!key) return
  try {
    store?.setItem(key, JSON.stringify(paper))
  } catch {
    // 同上
  }
}

export function loadLocalPaper<T>(visitorId: VisitorId, attemptId: string | number, store: KV | null = defaultStore()): T | null {
  const key = cacheKey('paper', visitorId, attemptId)
  if (!key) return null
  try {
    const text = store?.getItem(key)
    return text ? (JSON.parse(text) as T) : null
  } catch {
    return null
  }
}

export function clearLocalAttempt(visitorId: VisitorId, attemptId: string | number, store: KV | null = defaultStore()) {
  const answers = cacheKey('answers', visitorId, attemptId)
  const paper = cacheKey('paper', visitorId, attemptId)
  if (!answers || !paper) return
  try {
    store?.removeItem(answers)
    store?.removeItem(paper)
  } catch {
    // 忽略
  }
}

// ---------- 作答进度 ----------

export function isAnswered(answers: ExamAnswers, key: string): boolean {
  return (answers[key]?.length ?? 0) > 0
}

export function answeredCount(questions: ExamQuestion[], answers: ExamAnswers): number {
  return questions.filter(q => isAnswered(answers, q.key)).length
}

/** 从 from 往后找第一道没答的题（找到末尾再从头找），都答完返回 -1 */
export function nextUnanswered(questions: ExamQuestion[], answers: ExamAnswers, from = 0): number {
  const n = questions.length
  for (let i = 0; i < n; i++) {
    const idx = (from + i) % n
    if (!isAnswered(answers, questions[idx].key)) return idx
  }
  return -1
}

/** 选择一个选项。单选、判断是替换；多选是勾选或取消，并按选项顺序排列 */
export function pickOption(q: ExamQuestion, current: string[] | undefined, value: string, checked?: boolean): string[] {
  if (q.kind !== 'multi') return [value]
  const set = new Set(current || [])
  const on = checked ?? !set.has(value)
  if (on) set.add(value)
  else set.delete(value)
  return q.options.map(o => o.value).filter(v => set.has(v))
}

export function questionKindText(kind: ExamQuestion['kind']): string {
  return kind === 'multi' ? '多选' : kind === 'judge' ? '判断' : '单选'
}

/** 交卷时的确认文案，没有漏答返回空串 */
export function submitConfirmText(unanswered: number): string {
  return unanswered > 0 ? `还有 ${unanswered} 题没答，漏答的题按答错计分，确定交卷？` : ''
}

export function fileSizeText(n: number): string {
  if (n >= 1024 * 1024 * 1024) return (n / 1024 / 1024 / 1024).toFixed(2) + ' GB'
  if (n >= 1024 * 1024) return (n / 1024 / 1024).toFixed(1) + ' MB'
  return Math.max(1, Math.round(n / 1024)) + ' KB'
}

/** 通识考试通过后，实名认证还没提交或被驳回时，引导去实名 */
export function needVerifyAfterExam(authStatus?: string): boolean {
  return authStatus === 'registered' || authStatus === 'rejected'
}
