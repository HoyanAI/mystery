import { test } from 'node:test'
import assert from 'node:assert/strict'
import { advanceBlocker, answerProgress, currentQuestion, hasAnswer, pendingForStep } from '../answerStep.ts'

const arrival = { moduleKey: 'store', questionKey: 'arrival', kind: 'single', required: true, title: '是否已到店' }
const evidence = { ...arrival, questionKey: 'evidence', title: '请上传门头照片', kind: 'image',
  attachment: { kind: 'image' as const, accept: ['jpg'], maxCount: 2 } }
const questionnaire = {
  versionId: '4', finished: false, totalCount: 5, completedCount: 0,
  modules: [{ moduleKey: 'store', title: '到店', questionKeys: ['arrival'] }],
  renderSchema: [], questions: [arrival]
}

test('进度按整次答题计数，跳题、补正及交卷前以服务端返回的题数为准', () => {
  assert.deepEqual(answerProgress(questionnaire), { total: 5, done: 0, remaining: 5, percentage: 0 })
  assert.deepEqual(answerProgress({ ...questionnaire, totalCount: 4, completedCount: 1 }),
    { total: 4, done: 1, remaining: 3, percentage: 25 })
  assert.deepEqual(answerProgress({ ...questionnaire, totalCount: 1, completedCount: 1, finished: true, questions: [] }),
    { total: 1, done: 1, remaining: 0, percentage: 100 })
})

test('总题数不可用或小于已答题数时不显示错误的进度条', () => {
  for (const totalCount of [0, NaN, 1]) {
    assert.equal(answerProgress({ ...questionnaire, totalCount, completedCount: 2 }), undefined)
  }
})

test('只展示后端指定的一道题，补正和跳转后不按已确认数推算题号', () => {
  assert.equal(currentQuestion(questionnaire), arrival)
  const next = { ...questionnaire, completedCount: 1, questions: [evidence],
    modules: [{ ...questionnaire.modules[0], questionKeys: ['evidence'] }] }
  assert.equal(currentQuestion(next), evidence)
  assert.equal(currentQuestion({ ...next, completedCount: 0 }), evidence)
  assert.equal(currentQuestion({ ...next, finished: true }), undefined)
  assert.equal(currentQuestion({ ...next, readonly: true }), undefined)
  assert.equal(currentQuestion({ ...next, questions: [arrival, evidence] }), undefined)
  assert.equal(currentQuestion({ ...next, questions: [arrival] }), undefined)
})

test('断网重新进题只恢复当前版本当前题、且比服务端新的草稿', () => {
  const current = { questionKey: 'arrival', value: 'yes', clientTime: 10 }
  const cached = { versionId: '4', currentModule: 'old', items: [{ ...current, questionKey: 'old' }, current] }
  assert.equal(pendingForStep(cached, 4, 'arrival', 9), current)
  assert.equal(pendingForStep(cached, 4, 'arrival', 10), undefined)
  assert.equal(pendingForStep(cached, 5, 'arrival', 9), undefined)
  assert.equal(pendingForStep(cached, 4, 'evidence', 0), undefined)
})

test('必填空值不前进，合法的零值可答，选答允许留空，断网不能确认', () => {
  for (const empty of [null, undefined, '', '  ', []]) {
    assert.equal(advanceBlocker(arrival, hasAnswer(empty), false, true), '请先回答本题')
    assert.equal(advanceBlocker({ ...arrival, required: false }, hasAnswer(empty), false, true), '')
  }
  for (const answer of [0, '否', ['选项一']]) {
    assert.equal(advanceBlocker(arrival, hasAnswer(answer), false, true), '')
    assert.match(advanceBlocker(arrival, hasAnswer(answer), false, false), /联网/)
  }
})

test('附件题须完成或移除未完成的上传，必传题至少有一份已保存附件', () => {
  assert.match(advanceBlocker(evidence, false, false, true), /先上传/)
  assert.match(advanceBlocker(evidence, true, true, true), /未完成/)
  assert.match(advanceBlocker({ ...evidence, required: false }, false, true, true), /未完成/)
  assert.equal(advanceBlocker(evidence, true, false, true), '')
})
