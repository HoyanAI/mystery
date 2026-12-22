import { test } from 'node:test'
import assert from 'node:assert/strict'
import { sanitize, moduleRules } from '../renderRules.ts'

test('去掉事件、钩子、函数字符串与注入字段', () => {
  const r = sanitize({
    type: 'input', field: 'q_1', title: '题',
    on: { change: 'function(){}' }, hook: { created: 'x' }, emit: ['a'], onClick: 'x',
    props: { onInput: 'x', placeholder: '请输入', fn: '$FN:function(){alert(1)}' },
    validate: [{ required: true, validator: '$FN:x' }],
    domProps: { innerHTML: '<img onerror=1>' },
    children: ['文字', '<script>1</script>', { type: 'div', on: {} }]
  })
  assert.deepEqual(r, {
    type: 'input', field: 'q_1', title: '题',
    props: { placeholder: '请输入' },
    validate: [{ required: true }],
    children: ['文字', { type: 'div' }]
  })
})

test('取模块规则并去掉容器', () => {
  const schema = [{ type: 'gsModule', field: 'm_1', children: [{ type: 'radio', field: 'q_1', gs: { score: 1 } }] }, { field: 'm_2', children: [] }]
  assert.deepEqual(moduleRules(schema, 'm_1'), [{ type: 'radio', field: 'q_1' }])
  assert.deepEqual(moduleRules(schema, 'nope'), [])
})

test('填写页保留旧版多行输入标识，并按真实评分控件和上限渲染', () => {
  const schema = [{ field: 'm_types', children: [
    { type: 'input', field: 'single' },
    { type: 'input', field: 'multiline', props: { type: 'textarea' }, gs: { kind: 'text' } },
    { type: 'slider', field: 'slide', gs: { maxRating: 25 } },
    { type: 'rate', field: 'stars', props: { count: 5 } },
    { type: 'rate', field: 'large', props: { count: 20 } }
  ] }]
  const rules = moduleRules(schema, 'm_types')
  assert.deepEqual(rules.map(r => r.type), ['input', 'textarea', 'gsRating', 'gsRating', 'gsRating'])
  assert.deepEqual(rules[1].props, { type: 'textarea', rows: 3 })
  assert.deepEqual(rules.slice(2).map(r => [r.props.slider, r.props.maxRating]), [[true, 25], [false, 5], [false, 20]])
})
