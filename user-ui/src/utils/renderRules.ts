// 渲染结构的安全过滤与分页：不执行结构里的任何脚本，服务端已拒绝，这里是第二道防线。

const DROP_KEYS = new Set([
  'on', 'hook', 'emit', 'emitPrefix', 'inject', 'effect', 'update', 'computed', 'link', 'control',
  'fetch', 'validator', 'domProps', 'innerHTML', 'nativeOn', 'directives', 'ref', 'gs', 'hidden', 'display'
])
const FN_PATTERN = /^\s*(\$FN|\$FNX|function\b|\(.*\)\s*=>|[\w$]+\s*=>)/i

function isDangerousString(s: string): boolean {
  return FN_PATTERN.test(s) || /<\s*script|javascript:/i.test(s)
}

/** 递归清洗：去掉事件、钩子、函数与可执行字符串 */
export function sanitize(node: any): any {
  if (Array.isArray(node)) return node.map(sanitize).filter(v => v !== undefined)
  if (node && typeof node === 'object') {
    const out: Record<string, any> = {}
    for (const [k, v] of Object.entries(node)) {
      if (DROP_KEYS.has(k) || /^on[A-Z]/.test(k) || k.startsWith('__')) continue
      if (typeof v === 'function') continue
      const c = sanitize(v)
      if (c !== undefined) out[k] = c
    }
    return out
  }
  if (typeof node === 'function') return undefined
  if (typeof node === 'string' && isDangerousString(node)) return undefined
  return node
}

export interface PageRule {
  field?: string
  type?: string
  [k: string]: any
}

/** 取某模块的题目规则（去掉 gsModule 容器），已清洗 */
export function moduleRules(renderSchema: any[], moduleKey: string): PageRule[] {
  const m = (renderSchema || []).find(r => r && r.field === moduleKey)
  const children = Array.isArray(m?.children) ? m.children : []
  return children.filter((c: any) => c && typeof c === 'object').map((c: PageRule) => {
    const rule: PageRule = sanitize(c)
    const kind = c.gs?.kind
    if (rule.type === 'textarea' || (rule.type === 'input' && (rule.props?.type === 'textarea' || kind === 'textarea'))) {
      rule.type = 'textarea'
      rule.props = { ...rule.props, type: 'textarea', rows: rule.props?.rows || 3 }
    }
    if (rule.type === 'slider' || rule.type === 'rate') {
      const isSlider = rule.type === 'slider'
      const maxRating = Number(c.gs?.maxRating ?? (isSlider ? rule.props?.max : rule.props?.count) ?? 5)
      rule.type = 'gsRating'
      rule.props = {
        disabled: rule.props?.disabled || rule.props?.readonly,
        slider: isSlider,
        allowHalf: !isSlider && rule.props?.allowHalf === true,
        maxRating: Number.isInteger(maxRating) && maxRating > 0 && maxRating <= 1000 ? maxRating : 5,
        label: typeof rule.title === 'string' ? rule.title : '评分'
      }
    }
    return rule
  })
}
