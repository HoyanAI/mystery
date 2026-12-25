import type { QuestionMeta, QuestionnaireVo } from '../api/task'
import type { AnswerItem, PendingState } from './answerQueue'

/** 以服务端确认的进度为准，编辑、保存草稿都不增加已答数。 */
export function answerProgress({ totalCount: total, completedCount: done }: QuestionnaireVo) {
  if (!Number.isInteger(total) || total <= 0 || !Number.isInteger(done) || done < 0 || done > total) return
  return { total, done, remaining: total - done, percentage: done / total * 100 }
}

/** 题目顺序由服务端决定。遇到旧版全卷响应或异常数据时，不猜测当前题。 */
export function currentQuestion(q: QuestionnaireVo): QuestionMeta | undefined {
  if (q.readonly || q.finished || q.questions?.length !== 1) return
  const question = q.questions[0]
  if (!question?.questionKey || !q.modules?.some(m =>
    m.moduleKey === question.moduleKey && m.questionKeys?.includes(question.questionKey)
  )) return
  return question
}

/** 断网恢复时，不能把上道题或旧版本的草稿发给当前题。 */
export function pendingForStep(
  cached: PendingState, versionId: number | string, key: string, serverTime: number
): AnswerItem | undefined {
  if (String(cached.versionId) !== String(versionId)) return
  return cached.items.find(item => item.questionKey === key && item.clientTime > serverTime)
}

export function hasAnswer(value: unknown): boolean {
  if (Array.isArray(value)) return value.length > 0
  return value !== null && value !== undefined && String(value).trim() !== ''
}

/** 只检查本题。格式、跳题和锁题仍由服务端最终核对。 */
export function advanceBlocker(
  question: QuestionMeta, answered: boolean, attachmentPending: boolean, online: boolean
): string {
  if (!online) return '网络已断开，请联网后再继续'
  if (attachmentPending) return '附件尚未处理完，请完成上传或移除未完成的文件'
  if (question.required && !answered) return question.attachment ? '请先上传本题所需的附件' : '请先回答本题'
  return ''
}
