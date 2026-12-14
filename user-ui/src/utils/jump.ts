// 跳转计算：与后端 JumpEngine 同一算法（共用测试数据 questionnaire-vectors.json）。
// 题目按模块顺序、模块内顺序拼成全局序列，从前往后算一次：未被跳过的单选题，作答为带跳转的选项时，
// 把它与目标题之间（不含两端）的题标记为跳过；目标为 $end 表示跳到序列末尾；已被跳过的题自身的跳转失效；
// 某模块的题全部被跳过时整页略过。本文件不依赖其他模块，Node 测试直接加载。

export const JUMP_END = '$end'

export interface JumpQuestion {
  questionKey: string
  kind: string
  /** 选项值 → 目标题标识或 $end */
  jumps?: Record<string, string> | null
}

export interface JumpModule {
  moduleKey: string
  questionKeys: string[]
}

export interface JumpResult {
  skipped: Set<string>
  skippedModules: Set<string>
}

/** 与后端 AnswerValues.normalizeNumber 一致：去掉多余的 0，不用科学计数法 */
function normalizeNumber(n: number): string | null {
  if (!Number.isFinite(n)) return null
  if (n === 0) return '0'
  let s = String(n)
  if (/e/i.test(s)) {
    s = n.toFixed(20)
    if (s.includes('.')) s = s.replace(/0+$/, '').replace(/\.$/, '')
  }
  return s
}

/** 单选的选项值：非空字符串或数值，其他返回 null */
export function asOptionValue(v: unknown): string | null {
  if (typeof v === 'string') return v === '' ? null : v
  if (typeof v === 'number') return normalizeNumber(v)
  return null
}

export function computeJumps(
  modules: JumpModule[],
  questions: JumpQuestion[],
  answers: Record<string, unknown>
): JumpResult {
  const byKey = new Map<string, JumpQuestion>()
  for (const q of questions) byKey.set(q.questionKey, q)
  const seq: JumpQuestion[] = []
  for (const m of modules) {
    for (const k of m.questionKeys) {
      const q = byKey.get(k)
      if (q) seq.push(q)
    }
  }
  const index = new Map<string, number>()
  seq.forEach((q, i) => index.set(q.questionKey, i))

  const skipped = new Set<string>()
  for (let i = 0; i < seq.length; i++) {
    const q = seq[i]
    if (skipped.has(q.questionKey) || q.kind !== 'single' || !q.jumps) continue
    const chosen = asOptionValue(answers[q.questionKey])
    const target = chosen === null ? undefined : q.jumps[chosen]
    if (target === undefined || target === null) continue
    const t = target === JUMP_END ? seq.length : index.get(target) ?? -1
    // 目标不存在或不在后面：发布检查会拦住，这里忽略
    if (t <= i) continue
    for (let k = i + 1; k < t; k++) skipped.add(seq[k].questionKey)
  }

  const skippedModules = new Set<string>()
  for (const m of modules) {
    const keys = m.questionKeys.filter(k => byKey.has(k))
    if (keys.length > 0 && keys.every(k => skipped.has(k))) skippedModules.add(m.moduleKey)
  }
  return { skipped, skippedModules }
}
