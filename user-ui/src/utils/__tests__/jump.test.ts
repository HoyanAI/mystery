import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { computeJumps, asOptionValue, type JumpModule, type JumpQuestion } from '../jump.ts'

const file = new URL('../../../../sparkone-modules/sparkone-gs/src/test/resources/gs/questionnaire-vectors.json', import.meta.url)
const data = JSON.parse(readFileSync(file, 'utf8'))

interface Rule { field: string; children?: Rule[]; gs?: { kind?: string; jumps?: Record<string, string> } }

function toMeta(schema: Rule[]) {
  const modules: JumpModule[] = []
  const questions: JumpQuestion[] = []
  for (const m of schema) {
    const keys: string[] = []
    for (const q of m.children ?? []) {
      keys.push(q.field)
      questions.push({ questionKey: q.field, kind: q.gs?.kind ?? '', jumps: q.gs?.jumps ?? null })
    }
    modules.push({ moduleKey: m.field, questionKeys: keys })
  }
  return { modules, questions }
}

const sorted = (s: Iterable<string>) => [...s].sort()

for (const c of data.cases) {
  test(`共用测试数据：${c.name}`, () => {
    const { modules, questions } = toMeta(c.schema)
    const r = computeJumps(modules, questions, c.answers)
    assert.deepEqual(sorted(r.skipped), sorted(c.expected.skipped))
    assert.deepEqual(sorted(r.skippedModules), sorted(c.expected.skippedModules))
  })
}

test('共用测试数据不为空', () => {
  assert.ok(data.cases.length >= 20)
})

test('选项值归一化与后端一致', () => {
  assert.equal(asOptionValue(1.0), '1')
  assert.equal(asOptionValue(1.50), '1.5')
  assert.equal(asOptionValue(1e-7), '0.0000001')
  assert.equal(asOptionValue(''), null)
  assert.equal(asOptionValue(['a']), null)
  assert.equal(asOptionValue({ judged: 1 }), null)
})
