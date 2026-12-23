import { test } from 'node:test'
import assert from 'node:assert/strict'
import { isReleased, taskStatusText } from '../task.ts'

test('已提交分组中只有放行任务收起答卷，列表和详情显示已放行', () => {
  for (const status of ['scoring', 'qc', 'released']) {
    const task = { status, visitorStatus: 'submitted' as const }
    assert.equal(isReleased(task), status === 'released')
    assert.equal(taskStatusText(task), status === 'released' ? '已放行' : '已提交')
  }
})

test('待补正仍显示补正状态', () => {
  assert.equal(taskStatusText({ status: 'returned', visitorStatus: 'returned' }), '待补正')
})
