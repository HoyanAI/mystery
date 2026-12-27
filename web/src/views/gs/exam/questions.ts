import type { ExamOption, ExamQuestion, QuestionKind } from '@/api/gs/exam/types';

export const MAX_QUESTIONS = 200;
export const MAX_OPTIONS = 20;
export const MAX_MATERIALS = 10;

export const KIND_LABEL: Record<string, string> = { single: '单选', multi: '多选', judge: '判断' };

const JUDGE_OPTIONS: ExamOption[] = [
  { value: 'true', label: '正确' },
  { value: 'false', label: '错误' }
];

const LETTERS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';

/** 选项在界面上的序号：第几个就是 A、B、C…，与存储的 value 无关 */
export const optionLetter = (index: number): string => LETTERS[index] ?? String(index + 1);

/** 生成卷内没用过的题目标识 */
export function nextQuestionKey(questions: Pick<ExamQuestion, 'key'>[]): string {
  const used = new Set(questions.map((q) => q.key));
  for (let i = questions.length + 1; ; i++) {
    if (!used.has('q' + i)) return 'q' + i;
  }
}

/** 取一个这道题没用过的选项标识 */
function nextOptionValue(options: ExamOption[]): string {
  const used = new Set(options.map((o) => o.value));
  for (let i = 0; ; i++) {
    const v = i < LETTERS.length ? LETTERS[i] : 'O' + i;
    if (!used.has(v)) return v;
  }
}

export function newQuestion(kind: QuestionKind, questions: Pick<ExamQuestion, 'key'>[]): ExamQuestion {
  const base = { key: nextQuestionKey(questions), kind, title: '', score: 1, analysis: '' };
  if (kind === 'judge') return { ...base, options: JUDGE_OPTIONS.map((o) => ({ ...o })), answer: ['true'] };
  return { ...base, options: [{ value: 'A', label: '' }, { value: 'B', label: '' }], answer: [] };
}

export function addOption(q: ExamQuestion): void {
  if (q.kind === 'judge' || q.options.length >= MAX_OPTIONS) return;
  q.options.push({ value: nextOptionValue(q.options), label: '' });
}

/** 删除选项，同时把它从正确答案里去掉。至少保留两个选项 */
export function removeOption(q: ExamQuestion, index: number): void {
  if (q.kind === 'judge' || q.options.length <= 2) return;
  const [removed] = q.options.splice(index, 1);
  q.answer = q.answer.filter((v) => v !== removed?.value);
}

/** 勾选或取消正确答案：单选和判断只留一个，多选可多个。答案按选项顺序排列 */
export function toggleAnswer(q: ExamQuestion, value: string, checked: boolean): void {
  const set = new Set(q.kind === 'multi' ? q.answer : []);
  if (checked) set.add(value);
  else set.delete(value);
  q.answer = q.options.map((o) => o.value).filter((v) => set.has(v));
}

/** 单选或判断只能一个答案；多选改成单选时只留第一个 */
export function keepSingleAnswer(q: ExamQuestion): void {
  if (q.kind !== 'multi' && q.answer.length > 1) q.answer = q.answer.slice(0, 1);
}

/** 复制一道题放在原题后面，用新标识 */
export function duplicateQuestion(list: ExamQuestion[], index: number): void {
  const src = list[index];
  if (!src || list.length >= MAX_QUESTIONS) return;
  const copy: ExamQuestion = JSON.parse(JSON.stringify(src));
  copy.key = nextQuestionKey(list);
  list.splice(index + 1, 0, copy);
}

export function moveQuestion(list: ExamQuestion[], index: number, delta: -1 | 1): void {
  const target = index + delta;
  if (target < 0 || target >= list.length) return;
  [list[index], list[target]] = [list[target], list[index]];
}

/** 导入的题目追加到末尾；标识与已有题冲突时换新标识。超出上限返回 false，不追加 */
export function appendImported(list: ExamQuestion[], imported: ExamQuestion[]): boolean {
  if (list.length + imported.length > MAX_QUESTIONS) return false;
  for (const q of imported) {
    const used = new Set(list.map((x) => x.key));
    list.push(used.has(q.key) ? { ...q, key: nextQuestionKey(list) } : q);
  }
  return true;
}

/** 与发布时的检查一致，返回全部问题（空表示可以发布）。保存草稿不要求通过 */
export function checkQuestions(questions: ExamQuestion[]): string[] {
  const problems: string[] = [];
  if (!questions.length) problems.push('试卷至少要有一道题');
  questions.forEach((q, i) => {
    const at = '第 ' + (i + 1) + ' 题：';
    if (!q.title.trim()) problems.push(at + '题干不能为空');
    if (!Number.isInteger(q.score) || q.score < 1 || q.score > 100) problems.push(at + '分值必须是 1 到 100 的整数');
    if (q.options.length < 2) problems.push(at + '至少要有两个选项');
    const labels = new Set<string>();
    for (const o of q.options) {
      const label = o.label.trim();
      if (!label) problems.push(at + '选项内容不能为空');
      else if (labels.has(label)) problems.push(at + '选项“' + label + '”重复');
      labels.add(label);
    }
    const values = new Set(q.options.map((o) => o.value));
    if (!q.answer.length) problems.push(at + '没有设置正确答案');
    else if (!q.answer.every((v) => values.has(v))) problems.push(at + '正确答案不在选项里');
    else if (q.kind !== 'multi' && q.answer.length !== 1) problems.push(at + '只能有一个正确答案');
  });
  return problems;
}

/** 答错率，没有交卷时为空 */
export function wrongRate(wrongCount: number, submitCount: number): number | undefined {
  if (!submitCount) return undefined;
  return Math.min(1, wrongCount / submitCount);
}

export const formatRate = (rate?: number): string => (rate === undefined ? '-' : (rate * 100).toFixed(1) + '%');

export interface WrongRow {
  no: number;
  key: string;
  kind: string;
  title: string;
  wrongCount: number;
  rate?: number;
}

/** 给每题算出答错率；sort 为 desc 或 asc 时按答错率排序（没有答错率的排最后），否则保持题目顺序 */
export function buildWrongRows(
  questions: { no: number; key: string; kind: string; title: string; wrongCount: number }[],
  submitCount: number,
  sort?: 'asc' | 'desc' | null
): WrongRow[] {
  const rows = questions.map((q) => ({ ...q, rate: wrongRate(q.wrongCount, submitCount) }));
  if (!sort) return rows;
  const dir = sort === 'asc' ? 1 : -1;
  return rows.sort((a, b) => {
    if (a.rate === undefined || b.rate === undefined) return Number(a.rate === undefined) - Number(b.rate === undefined);
    return (a.rate - b.rate) * dir || a.no - b.no;
  });
}

/** 重置次数：只对未通过且已交卷的记录开放 */
export const canResetAttempt = (row: { passed?: boolean; status: string }): boolean => !row.passed && row.status === 'submitted';

/** 多行失败原因拆成逐行 */
export const splitLines = (msg: string): string[] => msg.split(/\r?\n/).map((s) => s.trim()).filter(Boolean);

export function paperStateLabel(p: { latestVersionNo: number; changed: boolean }): string {
  if (p.latestVersionNo <= 0) return '未发布';
  return p.changed ? '有未发布修改' : '已发布';
}
