import { test } from 'node:test'
import assert from 'node:assert/strict'
import { filterItems, formatAmount, formatMoney, hasPending, itemTime, sumAmount, toCents } from '../income.ts'

test('toCents 处理字符串与异常值', () => {
  assert.equal(toCents('12.34'), 1234)
  assert.equal(toCents('0.1') + toCents('0.2'), 30)
  assert.equal(toCents(''), 0)
  assert.equal(toCents(undefined), 0)
  assert.equal(toCents('abc'), 0)
})

test('formatAmount 千分位与两位小数', () => {
  assert.equal(formatAmount('1234.5'), '1,234.50')
  assert.equal(formatAmount('0'), '0.00')
  assert.equal(formatAmount('1000000'), '1,000,000.00')
  assert.equal(formatAmount('-5.5'), '-5.50')
  assert.equal(formatMoney('88'), '¥88.00')
  assert.equal(formatMoney('-3'), '-¥3.00')
})

test('sumAmount 无浮点误差', () => {
  assert.equal(sumAmount([{ amount: '0.1' }, { amount: '0.2' }]), '0.30')
  assert.equal(sumAmount([]), '0.00')
})

test('filterItems 按状态筛选', () => {
  const items = [{ status: 'pending' as const }, { status: 'exported' as const }, { status: 'pending' as const }]
  assert.equal(filterItems(items, 'all').length, 3)
  assert.equal(filterItems(items, 'pending').length, 2)
  assert.equal(filterItems(items, 'exported').length, 1)
})

test('hasPending 与 itemTime', () => {
  assert.equal(hasPending('0.00'), false)
  assert.equal(hasPending('10'), true)
  assert.equal(itemTime({ status: 'pending', createTime: 'c', exportedTime: null }), 'c')
  assert.equal(itemTime({ status: 'exported', createTime: 'c', exportedTime: 'e' }), '出表 e')
})
