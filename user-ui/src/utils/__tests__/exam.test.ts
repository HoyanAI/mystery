import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  answeredCount, attemptsText, clearLocalAttempt, examActions, examNeedsAttention,
  isExamNetworkError, loadLocalAnswers, loadLocalPaper, nextUnanswered, passRequirementText, pickOption, sanitizeAnswers,
  saveLocalAnswers, saveLocalPaper, submitConfirmText
} from '../exam.ts'

function memory() {
  const m = new Map<string, string>()
  return {
    getItem: (k: string) => m.get(k) ?? null,
    setItem: (k: string, v: string) => { m.set(k, v) },
    removeItem: (k: string) => { m.delete(k) },
    size: () => m.size
  }
}

const opts = [{ value: 'A', label: 'a' }, { value: 'B', label: 'b' }, { value: 'C', label: 'c' }]
const qs = [
  { key: 'q1', kind: 'single' as const, title: '一', options: opts },
  { key: 'q2', kind: 'multi' as const, title: '二', options: opts },
  { key: 'q3', kind: 'judge' as const, title: '三', options: [{ value: 'true', label: '正确' }, { value: 'false', label: '错误' }] }
]

const base = {
  target: 'global', paperName: 'p', state: 'todo' as const, questionCount: 3, passRate: 100,
  maxAttempts: 3, usedAttempts: 0, materials: [{ materialId: 1, title: 'm', kind: 'pdf' as const, fileSize: 1, viewed: false }]
}

test('及格要求和次数文案', () => {
  assert.equal(passRequirementText(100), '全部答对')
  assert.equal(passRequirementText(80), '得分达到总分的 80%')
  assert.equal(attemptsText(0, 2), '不限次数，已考 2 次')
  assert.equal(attemptsText(3, 1), '共 3 次机会，已考 1 次')
})

test('材料没看完时开始、再考置灰并说明原因，继续考试不受限', () => {
  const todo = examActions(base)
  assert.equal(todo.primary?.kind, 'start')
  assert.equal(todo.primary?.disabled, true)
  assert.match(todo.hint, /已看 0\/1/)
  const seen = { ...base, materials: [{ ...base.materials[0], viewed: true }] }
  assert.equal(examActions(seen).primary?.disabled, false)
  assert.equal(examActions({ ...base, state: 'failed', lastAttemptId: 9 }).primary?.kind, 'retry')
  assert.equal(examActions({ ...base, state: 'failed', lastAttemptId: 9 }).secondary?.kind, 'result')
  const doing = examActions({ ...base, state: 'doing', attemptId: 5 })
  assert.equal(doing.primary?.kind, 'continue')
  assert.equal(doing.primary?.disabled, false)
  assert.equal(examActions({ ...base, materials: [] }).primary?.disabled, false)
})

test('次数用完没有主按钮，提示联系工作人员', () => {
  const r = examActions({ ...base, state: 'exhausted', lastAttemptId: 3 })
  assert.equal(r.primary, null)
  assert.match(r.hint, /联系工作人员/)
  assert.equal(r.secondary?.kind, 'result')
})

test('通识通过后按实名状态决定主按钮', () => {
  const passed = { ...base, state: 'passed' as const, lastAttemptId: 7 }
  assert.equal(examActions(passed, true).primary?.kind, 'verify')
  assert.equal(examActions(passed, false).primary?.kind, 'result')
  assert.equal(examActions({ ...passed, target: '123' }, true).primary?.kind, 'result')
  assert.equal(examActions({ ...base, state: 'reusable' }).primary?.kind, 'claim')
})

test('首页只提醒没通过的状态', () => {
  for (const s of ['todo', 'doing', 'failed', 'exhausted', 'reusable'] as const) assert.equal(examNeedsAttention(s), true)
  assert.equal(examNeedsAttention('passed'), false)
})

test('本地作答存取：过滤无效题和选项，交卷后清掉', () => {
  const store = memory()
  const a = '2001234567890123456'
  const b = '2001234567890123457'
  saveLocalAnswers(a, 10, { q1: ['A'], q2: ['A', 'C', 'X'], q9: ['A'], q3: [] }, store)
  saveLocalPaper(a, 10, { questions: qs }, store)
  assert.deepEqual(loadLocalAnswers(a, 10, qs, store), { q1: ['A'], q2: ['A', 'C'] })
  assert.deepEqual(loadLocalPaper(a, 10, store), { questions: qs })
  assert.deepEqual(loadLocalAnswers(a, 11, qs, store), {})
  assert.deepEqual(loadLocalAnswers(b, 10, qs, store), {})
  assert.equal(loadLocalPaper(b, 10, store), null)
  saveLocalAnswers(b, 10, { q1: ['B'] }, store)
  saveLocalPaper(b, 10, { questions: qs }, store)
  clearLocalAttempt(a, 10, store)
  assert.equal(store.size(), 2)
  assert.deepEqual(loadLocalAnswers(a, 10, qs, store), {})
  assert.equal(loadLocalPaper(a, 10, store), null)
  assert.deepEqual(loadLocalAnswers(b, 10, qs, store), { q1: ['B'] })
  assert.deepEqual(loadLocalPaper(b, 10, store), { questions: qs })
})

test('本地数据损坏或存储不可用时不报错', () => {
  const store = memory()
  store.setItem('exam-answers:visitor:11:1', '{坏')
  assert.deepEqual(loadLocalAnswers(11, 1, qs, store), {})
  assert.deepEqual(loadLocalAnswers(11, 1, qs, null), {})
  saveLocalAnswers(11, 1, {}, null)
  const full = { ...memory(), setItem() { throw new Error('满') } }
  saveLocalAnswers(11, 1, { q1: ['A'] }, full)
  assert.deepEqual(sanitizeAnswers(qs, { q1: ['A', 'B'] }), { q1: ['A'] })
})

test('未核验身份忽略本地缓存，旧格式也不会归到当前访员', () => {
  const store = memory()
  store.setItem('exam-answers:1', JSON.stringify({ q1: ['A'] }))
  store.setItem('exam-paper:1', JSON.stringify({ questions: qs }))
  assert.deepEqual(loadLocalAnswers(11, 1, qs, store), {})
  assert.equal(loadLocalPaper(11, 1, store), null)
  saveLocalAnswers(11, 1, { q1: ['A'] }, store)
  saveLocalPaper(11, 1, { questions: qs }, store)
  saveLocalAnswers(null, 1, { q1: ['B'] }, store)
  saveLocalPaper(undefined, 1, { questions: qs }, store)
  clearLocalAttempt('', 1, store)
  assert.equal(store.size(), 4)
  assert.deepEqual(loadLocalAnswers(null, 1, qs, store), {})
  assert.equal(loadLocalPaper(undefined, 1, store), null)
})

test('只有网络错误允许读取缓存，业务拒绝和 HTTP 错误不会回退', () => {
  assert.equal(isExamNetworkError({ code: 'ERR_NETWORK' }), true)
  assert.equal(isExamNetworkError({ code: 'ECONNABORTED' }), true)
  assert.equal(isExamNetworkError({ code: 500 }), false)
  assert.equal(isExamNetworkError({ response: { status: 403 } }), false)
  assert.equal(isExamNetworkError({ code: 'ERR_CANCELED' }), false)
  assert.equal(isExamNetworkError(new Error('其他错误')), false)
})

test('选项选择：单选替换，多选按选项顺序勾选和取消', () => {
  assert.deepEqual(pickOption(qs[0], ['A'], 'B'), ['B'])
  assert.deepEqual(pickOption(qs[2], undefined, 'true'), ['true'])
  assert.deepEqual(pickOption(qs[1], ['C'], 'A'), ['A', 'C'])
  assert.deepEqual(pickOption(qs[1], ['A', 'C'], 'A'), ['C'])
  assert.deepEqual(pickOption(qs[1], ['A'], 'B', true), ['A', 'B'])
  assert.deepEqual(pickOption(qs[1], ['A'], 'A', false), [])
})

test('进度与未答题跳转', () => {
  const a = { q1: ['A'] }
  assert.equal(answeredCount(qs, a), 1)
  assert.equal(nextUnanswered(qs, a, 0), 1)
  assert.equal(nextUnanswered(qs, { q1: ['A'], q2: ['A'] }, 1), 2)
  assert.equal(nextUnanswered(qs, { q2: ['A'], q3: ['true'] }, 1), 0)
  assert.equal(nextUnanswered(qs, { q1: ['A'], q2: ['A'], q3: ['true'] }, 0), -1)
})

test('交卷确认文案说明漏答算错', () => {
  assert.equal(submitConfirmText(0), '')
  assert.match(submitConfirmText(2), /2 题.*答错/)
})

test('文件大小与实名引导', async () => {
  const { fileSizeText, needVerifyAfterExam } = await import('../exam.ts')
  assert.equal(fileSizeText(100), '1 KB')
  assert.equal(fileSizeText(5 * 1024 * 1024), '5.0 MB')
  assert.equal(needVerifyAfterExam('rejected'), true)
  assert.equal(needVerifyAfterExam('pending'), false)
  assert.equal(needVerifyAfterExam(undefined), false)
})
