import { test } from 'node:test'
import assert from 'node:assert/strict'
import { fillButtonText, isReleased, taskStatusText } from '../task.ts'

test('已提交不再提供查看答卷入口，列表和详情仍区分放行状态', () => {
  for (const status of ['scoring', 'qc', 'released']) {
    const task = { status, visitorStatus: 'submitted' as const }
    assert.equal(isReleased(task), status === 'released')
    assert.equal(fillButtonText(task.visitorStatus), '')
    assert.equal(taskStatusText(task), status === 'released' ? '已放行' : '已提交')
  }
})

test('待补正仍显示补正状态', () => {
  assert.equal(fillButtonText('returned'), '补正')
  assert.equal(taskStatusText({ status: 'returned', visitorStatus: 'returned' }), '待补正')
})
