import type { AppealActionName, AppealItem, AppealPreview, AppealQuestion } from '@/api/gs/appeal/types';

export const APPEAL_MAX_LEN = 2000;

type Tag = 'primary' | 'success' | 'warning' | 'info' | 'danger';

export const APPEAL_STATUS: Record<string, { label: string; type: Tag }> = {
  submitted: { label: '已提交', type: 'primary' },
  ops_checking: { label: '营运核查中', type: 'primary' },
  pending_am: { label: '待 AM 裁定', type: 'warning' },
  rejected: { label: '已驳回', type: 'danger' },
  adjusted: { label: '已改分', type: 'success' },
  closed: { label: '已关闭', type: 'info' }
};

export const APPEAL_STATUS_OPTIONS = Object.entries(APPEAL_STATUS).map(([value, v]) => ({ value, label: v.label }));

export const statusMeta = (s: string | null | undefined): { label: string; type: Tag } => APPEAL_STATUS[s ?? ''] ?? { label: s || '—', type: 'info' };

/** 步骤条：已关闭时当前停在最后一步 */
export const APPEAL_STEPS = ['已提交', '营运核查', 'AM 裁定', '结案'];

/** 步骤条当前下标（从 0 起），已关闭为 4（全部完成） */
export const stepIndex = (s: string | null | undefined): number => {
  switch (s) {
    case 'submitted': return 0;
    case 'ops_checking': return 1;
    case 'pending_am': return 2;
    case 'rejected':
    case 'adjusted': return 3;
    case 'closed': return 4;
    default: return 0;
  }
};

export type AppealAction = AppealActionName;

export const ACTION_LABEL: Record<AppealAction, string> = {
  withdraw: '撤回',
  confirm: '确认结案',
  accept: '受理',
  check: '核查完成',
  reject: '驳回',
  adjust: '改分',
  close: '关闭工单'
};

const ACTION_PERM: Record<AppealAction, string> = {
  withdraw: 'gs:appeal:submit',
  confirm: 'gs:appeal:submit',
  accept: 'gs:appeal:check',
  check: 'gs:appeal:check',
  reject: 'gs:appeal:decide',
  adjust: 'gs:appeal:decide',
  close: 'gs:appeal:close'
};

/** 可显示的操作：后端 actions 包含，且有对应权限码 */
export const availableActions = (actions: readonly string[] | null | undefined, has: (perm: string) => boolean): AppealAction[] =>
  (actions ?? []).filter((a): a is AppealAction => a in ACTION_PERM && has(ACTION_PERM[a as AppealAction]));

/** 需要填写说明的操作：返回输入框标题，无需输入返回空串 */
export const noteLabel = (a: AppealAction): string => (a === 'check' ? '核查说明' : a === 'reject' ? '驳回原因' : a === 'close' ? '关闭原因' : '');

/** 说明是否必填：核查完成可不填 */
export const noteRequired = (a: AppealAction): boolean => a !== 'check';

export const validateContent = (v: string | null | undefined): string => {
  const t = (v ?? '').trim();
  if (!t) return '请填写申诉说明';
  if (t.length > APPEAL_MAX_LEN) return `申诉说明不能超过 ${APPEAL_MAX_LEN} 字`;
  return '';
};

export const validateNote = (v: string | null | undefined, label: string): string => ((v ?? '').trim() ? '' : `请填写${label}`);

const num = (v: unknown): number | null => (v === null || v === undefined || v === '' ? null : Number(v));

/** 判定分校验：0 到分值、最多 2 位小数 */
export const validateJudged = (judged: number | null | undefined, max: number | string | null | undefined): string => {
  if (judged === null || judged === undefined) return '';
  if (typeof judged !== 'number' || Number.isNaN(judged)) return '请输入数字';
  if (judged < 0) return '不能小于 0';
  if (max !== null && max !== undefined && max !== '' && judged > Number(max)) return `不能超过分值 ${max}`;
  if (Math.round(judged * 100) / 100 !== judged) return '最多 2 位小数';
  return '';
};

/** 单题编辑：judged 用于判定题，value 用于计分题（dirty 才算改动） */
export interface AppealEdit {
  judged: number | null;
  value: unknown;
  dirty: boolean;
  comment: string;
}

/** 初始值取当前最终值；已有申诉调整的预填其调整内容与备注 */
export const initAppealEdit = (q: AppealQuestion): AppealEdit => ({
  judged: q.appealAdjusted && num(q.appealJudged) !== null ? num(q.appealJudged) : num(q.judged),
  value: q.appealAdjusted && q.appealValue !== null && q.appealValue !== undefined ? q.appealValue : (q.answer ?? (q.kind === 'multi' ? [] : null)),
  dirty: false,
  comment: q.appealAdjusted ? (q.appealComment ?? '') : ''
});

const sameJson = (a: unknown, b: unknown) => JSON.stringify(a ?? null) === JSON.stringify(b ?? null);

/** 答案是否为空：空串、空数组、null */
export const isEmptyValue = (v: unknown): boolean => v === null || v === undefined || v === '' || (Array.isArray(v) && v.length === 0);

/** 是否有改动 */
export const isChanged = (q: AppealQuestion, e: AppealEdit | undefined): boolean => {
  if (!e || q.skipped) return false;
  if (q.judgeEditable) return e.judged !== null && e.judged !== num(q.judged);
  if (q.valueEditable) return e.dirty && !isEmptyValue(e.value) && !sameJson(e.value, q.answer);
  return false;
};

/** 收集改分条目（只含改动的题） */
export const collectItems = (questions: AppealQuestion[], edits: Record<string, AppealEdit>): AppealItem[] => {
  const items: AppealItem[] = [];
  for (const q of questions) {
    const e = edits[q.questionKey];
    if (!isChanged(q, e)) continue;
    items.push(
      q.judgeEditable
        ? { questionKey: q.questionKey, judged: e.judged, value: null, comment: e.comment.trim() }
        : { questionKey: q.questionKey, judged: null, value: e.value, comment: e.comment.trim() }
    );
  }
  return items;
};

/** 改分校验：返回第一条错误，没有返回空串 */
export const validateAdjust = (questions: AppealQuestion[], edits: Record<string, AppealEdit>, note: string): string => {
  for (const q of questions) {
    if (!isChanged(q, edits[q.questionKey]) || !q.judgeEditable) continue;
    const m = validateJudged(edits[q.questionKey].judged, q.maxScore);
    if (m) return `「${q.title}」判定分${m}`;
  }
  if (!collectItems(questions, edits).length) return '请至少修改一道题';
  return validateNote(note, '裁定说明');
};

/** 预览分数与当前对比：1 变高、-1 变低、0 不变 */
export const scoreDiff = (before: number | string | null | undefined, after: number | string | null | undefined): -1 | 0 | 1 => {
  if (before === null || before === undefined || before === '' || after === null || after === undefined || after === '') return 0;
  const d = Number(after) - Number(before);
  return Math.abs(d) < 0.005 || Number.isNaN(d) ? 0 : d > 0 ? 1 : -1;
};

/** 预览里某题的结果 */
export const previewQuestion = (p: AppealPreview | undefined, key: string) => p?.questions.find((q) => q.questionKey === key);

/** 按模块分组，保持原顺序 */
export const groupQuestions = (qs: AppealQuestion[]): Array<{ moduleKey: string; title: string; questions: AppealQuestion[] }> => {
  const out: Array<{ moduleKey: string; title: string; questions: AppealQuestion[] }> = [];
  for (const q of qs) {
    let g = out.find((x) => x.moduleKey === q.moduleKey);
    if (!g) out.push((g = { moduleKey: q.moduleKey, title: q.moduleTitle || q.moduleKey, questions: [] }));
    g.questions.push(q);
  }
  return out;
};

/** 处理记录动作文字 */
const LOG_ACTION: Record<string, string> = {
  submit: '提交申诉', withdraw: '撤回', accept: '受理', check: '核查完成', reject: '驳回', adjust: '改分', confirm: '确认结案', close: '关闭', auto_close: '系统自动结案'
};
export const logActionText = (a: string | null | undefined): string => LOG_ACTION[a ?? ''] ?? a ?? '—';

/** 答案显示 */
export const valueText = (q: Pick<AppealQuestion, 'kind' | 'options' | 'maxRating'>, v: unknown): string => {
  if (v === null || v === undefined || v === '') return '未作答';
  const lab = (x: unknown) => (q.options ?? []).find((o) => String(o.value) === String(x))?.label ?? String(x);
  if (Array.isArray(v)) return v.length ? v.map(lab).join('、') : '未作答';
  if (q.kind === 'rating' && q.maxRating) return `${v}/${q.maxRating}`;
  if (q.kind === 'single') return lab(v);
  return typeof v === 'object' ? JSON.stringify(v) : String(v);
};

/** 关键词只过滤题干，不修改完整题库或编辑状态。 */
export const filterQuestions = (questions: AppealQuestion[], keyword: string): AppealQuestion[] => {
  const term = keyword.trim().toLocaleLowerCase();
  return term ? questions.filter((q) => q.title.toLocaleLowerCase().includes(term)) : questions;
};

/** 按原文拆分匹配片段，由模板安全渲染。 */
export const highlightTitle = (title: string, keyword: string): Array<{ text: string; match: boolean }> => {
  const term = keyword.trim();
  if (!term) return [{ text: title, match: false }];
  const escaped = term.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  return title.split(new RegExp('(' + escaped + ')', 'gi')).map((text, i) => ({ text, match: i % 2 === 1 }));
};
