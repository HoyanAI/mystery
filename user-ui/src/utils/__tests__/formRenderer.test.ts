import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createRenderer, createSSRApp, h, nextTick, ref, resolveComponent, shallowRef } from 'vue'
import { parse } from 'vue/compiler-sfc'
import { renderToString } from 'vue/server-renderer'
import formCreatePackage from '@form-create/vant'
import installFormComponents from '@form-create/vant/auto-import.js'
import { moduleRules } from '../renderRules.ts'

// Node 读取 npm 的 CommonJS 入口，Vite 使用 ESM 的默认导出。
const formCreate = (formCreatePackage as unknown as { default?: typeof formCreatePackage }).default ?? formCreatePackage
const pageSource = readFileSync(new URL('../../pages/tasks/fill.vue', import.meta.url), 'utf8')
const template = parse(pageSource).descriptor.template?.content ?? ''
const formTag = template.match(/<(form-create[\w-]*)\b/)?.[1]
installFormComponents(formCreate)

test('填写页两页的真实 Vant 表单分别渲染选择题和文本题', async () => {
  assert.ok(formTag, '填写页应包含 form-create 渲染器')

  const schema = [
    { field: 'arrival', children: [{ type: 'radio', field: 'q_arrival', title: '是否到店', options: [{ label: '是', value: 'yes' }] }] },
    { field: 'evidence', children: [{ type: 'input', field: 'q_observation', title: '观察正文' }] }
  ]
  const renderPage = async (moduleKey: string) => {
    const rules = moduleRules(schema, moduleKey)
    const app = createSSRApp({ setup: () => () => h(resolveComponent(formTag), { rule: rules, option: { submitBtn: false, resetBtn: false } }) })
    app.use(formCreate)
    const html = await renderToString(app)
    assert.match(html, /<form\b[^>]*class="[^"]*van-form/)
    assert.doesNotMatch(html, /<(form-create[\w-]*|vanform)\b/i)
    return html
  }
  const first = await renderPage('arrival')
  assert.match(first, /是否到店/)
  assert.match(first, /role="radio"/)
  assert.doesNotMatch(first, /观察正文/)

  const second = await renderPage('evidence')
  assert.match(second, /观察正文/)
  assert.match(second, /<input\b/)
  assert.doesNotMatch(second, /是否到店/)
})

interface RenderNode {
  tag: string
  parent: RenderNode | null
  children: RenderNode[]
  text: string
  value: string
}

function node(tag: string, text = ''): RenderNode {
  return { tag, text, value: '', children: [], parent: null }
}

function remove(child: RenderNode) {
  if (!child.parent) return
  child.parent.children.splice(child.parent.children.indexOf(child), 1)
  child.parent = null
}

const renderer = createRenderer<RenderNode, RenderNode>({
  createElement: tag => node(tag),
  createText: text => node('#text', text),
  createComment: text => node('#comment', text),
  setText: (n, text) => { n.text = text },
  setElementText: (n, text) => { n.text = text; n.children = [] },
  patchProp: () => {},
  parentNode: n => n.parent,
  nextSibling: n => n.parent?.children[n.parent.children.indexOf(n) + 1] ?? null,
  insert(child, parent, anchor) {
    remove(child)
    child.parent = parent
    const at = anchor ? parent.children.indexOf(anchor) : -1
    parent.children.splice(at < 0 ? parent.children.length : at, 0, child)
  },
  remove
})

function textareaValues(n: RenderNode): string[] {
  return n.tag === 'textarea' ? [n.value] : n.children.flatMap(textareaValues)
}

test('覆盖口述答案原地更新实际 Vant textarea，保留另一题及控件实例', async () => {
  assert.ok(formTag)
  const ruleState = pageSource.match(/const rules = (ref|shallowRef)<PageRule\[\]>/)?.[1]
  assert.ok(ruleState, '填写页应声明问卷规则状态')
  const rules = (ruleState === 'ref' ? ref : shallowRef)([
    { type: 'input', field: 'q_story', title: '观察', value: '原答案', props: { type: 'textarea' } },
    { type: 'input', field: 'q_other', title: '另一题', value: '保留原样', props: { type: 'textarea' } }
  ])
  let api: { setValue: (key: string, text: string) => void; getValue: (key: string) => unknown } | undefined
  const root = node('root')
  const app = renderer.createApp({
    setup: () => () => h(resolveComponent(formTag), {
      rule: rules.value,
      option: { submitBtn: false, resetBtn: false },
      'onUpdate:api': (value: typeof api) => { api = value }
    })
  })
  // form-create 查找标题的原生 span 时，自定义渲染器不含浏览器的标签表。
  app.config.warnHandler = message => {
    if (!message.startsWith('Failed to resolve component: span')) throw new Error(message)
  }
  app.use(formCreate)
  app.mount(root)
  try {
    await nextTick()
    assert.ok(api)
    const mounted = api
    const form = root.children[0]
    assert.deepEqual(textareaValues(root), ['原答案', '保留原样'])
    mounted.setValue('q_story', '新口述答案')
    await nextTick()
    await nextTick()
    assert.equal(mounted.getValue('q_story'), '新口述答案')
    assert.deepEqual(textareaValues(root), ['新口述答案', '保留原样'])
    assert.equal(root.children[0], form)
  } finally {
    app.unmount()
  }
})
