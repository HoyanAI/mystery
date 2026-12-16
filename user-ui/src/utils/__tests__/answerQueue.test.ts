import { test } from 'node:test'
import assert from 'node:assert/strict'
import { applySaveResult, classifyError, createAnswerFlusher, mergeQueue, removeSent, loadPending, savePending, type StorageLike } from '../answerQueue.ts'

test('进页空队列后，首次编辑仍会发送', async () => {
  let pending = ''
  const sent: string[] = []
  const flush = createAnswerFlusher(async () => {
    if (pending) sent.push(pending)
    return false
  })
  await flush()
  pending = '第一次输入'
  await flush()
  assert.deepEqual(sent, ['第一次输入'])
})

test('发送中的新改动继续发送，提交与保存共用同一个等待信号', async () => {
  let pending = '第一次输入'
  const sent: string[] = []
  let finishFirst!: () => void
  const firstResponse = new Promise<void>(resolve => { finishFirst = resolve })
  const flush = createAnswerFlusher(async () => {
    const value = pending
    sent.push(value)
    if (sent.length === 1) await firstResponse
    return pending !== value
  })
  const saving = flush()
  await Promise.resolve()
  pending = '第二次输入'
  assert.equal(flush(), saving)
  finishFirst()
  await saving
  assert.deepEqual(sent, ['第一次输入', '第二次输入'])
})

test('同一题取 clientTime 较新的', () => {
  const r = mergeQueue([{ questionKey: 'q1', value: 'a', clientTime: 10 }], [{ questionKey: 'q1', value: 'b', clientTime: 5 }])
  assert.deepEqual(r, [{ questionKey: 'q1', value: 'a', clientTime: 10 }])
  const r2 = mergeQueue([{ questionKey: 'q1', value: 'a', clientTime: 10 }], [{ questionKey: 'q1', value: 'b', clientTime: 11 }])
  assert.equal(r2[0].value, 'b')
})

test('时间相同取后来的；结果按时间升序', () => {
  const r = mergeQueue(
    [{ questionKey: 'q2', value: 1, clientTime: 20 }, { questionKey: 'q1', value: 'x', clientTime: 10 }],
    [{ questionKey: 'q1', value: 'y', clientTime: 10 }, { questionKey: 'q3', value: 3, clientTime: 15 }]
  )
  assert.deepEqual(r.map(i => i.questionKey), ['q1', 'q3', 'q2'])
  assert.equal(r[0].value, 'y')
})

test('发送成功后保留期间更新过的题', () => {
  const queue = [
    { questionKey: 'q1', value: 'a', clientTime: 10 },
    { questionKey: 'q2', value: 'b', clientTime: 30 }
  ]
  const sent = [{ questionKey: 'q1', value: 'a', clientTime: 10 }, { questionKey: 'q2', value: 'b', clientTime: 20 }]
  assert.deepEqual(removeSent(queue, sent).map(i => i.questionKey), ['q2'])
})

function memory(): StorageLike & { map: Map<string, string> } {
  const map = new Map<string, string>()
  return { map, getItem: k => map.get(k) ?? null, setItem: (k, v) => void map.set(k, v), removeItem: k => void map.delete(k) }
}

test('本地存取按任务分开，空队列删除键', () => {
  const s = memory()
  savePending(1, { items: [{ questionKey: 'q1', value: 1, clientTime: 1 }], currentModule: 'm1' }, s)
  savePending(2, { items: [], currentModule: null }, s)
  assert.equal(loadPending(1, s).items.length, 1)
  assert.equal(loadPending(1, s).currentModule, 'm1')
  assert.equal(loadPending(2, s).items.length, 0)
  savePending(1, { items: [], currentModule: null }, s)
  assert.equal(s.map.size, 0)
})

test('存储异常与脏数据都当空', () => {
  const bad: StorageLike = {
    getItem() { throw new Error('denied') },
    setItem() { throw new Error('denied') },
    removeItem() { throw new Error('denied') }
  }
  assert.deepEqual(loadPending(1, bad), { items: [], currentModule: null })
  savePending(1, { items: [{ questionKey: 'q', value: 1, clientTime: 1 }], currentModule: null }, bad)
  const s = memory()
  s.setItem('gs:answers:1', '{not json')
  assert.deepEqual(loadPending(1, s), { items: [], currentModule: null })
  assert.deepEqual(loadPending(1, null), { items: [], currentModule: null })
})

test('保存结果逐项处理：saved、skipped、rejected 移出，未提到的保留', () => {
  const sent = [1, 2, 3, 4].map(n => ({ questionKey: 'q' + n, value: n, clientTime: 10 }))
  const r = applySaveResult(sent, sent, {
    saved: ['q1'],
    skipped: [{ questionKey: 'q2', serverValue: 'x', serverClientTime: 99 }],
    rejected: [{ questionKey: 'q3', message: '超出范围' }]
  })
  assert.deepEqual(r.queue.map(i => i.questionKey), ['q4'])
  assert.equal(r.skipped[0].serverValue, 'x')
  assert.equal(r.rejected[0].message, '超出范围')
})

test('保存期间又改过的题不会被移出', () => {
  const sent = [{ questionKey: 'q1', value: 'a', clientTime: 10 }]
  const queue = [{ questionKey: 'q1', value: 'b', clientTime: 20 }]
  assert.equal(applySaveResult(queue, sent, { saved: ['q1'] }).queue.length, 1)
})

test('结果为空时整批保留', () => {
  const q = [{ questionKey: 'q1', value: 1, clientTime: 1 }]
  assert.equal(applySaveResult(q, q, null).queue.length, 1)
})

test('错误分类：无响应是网络错误，HTTP 与业务错误是服务端错误', () => {
  assert.equal(classifyError({ code: 'ERR_NETWORK', message: 'Network Error' }), 'network')
  assert.equal(classifyError({ code: 'ECONNABORTED' }), 'network')
  assert.equal(classifyError(new Error('x')), 'network')
  assert.equal(classifyError({ response: { status: 500 } }), 'server')
  assert.equal(classifyError({ code: 500, data: null }), 'server')
})
