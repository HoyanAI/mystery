import type { JudgementItem, ReviewDictation, ModuleScore, QuestionOption, ReviewQuestion, StepOption } from '@/api/gs/review/types';
import { ATTACHMENT_KINDS } from '../questionnaire/schema/convert';

/** 单题的编辑状态 */
export interface QuestionEdit {
  judged: number | null;
  comment: string;
  value: unknown;
  valueDirty: boolean;
}

const EMPTY = '未作答';

const optionLabel = (options: QuestionOption[] | null | undefined, v: unknown): string => {
  const hit = (options ?? []).find((o) => String(o.value) === String(v));
  return hit ? hit.label : String(v);
};

/** 答案的显示文字：附件题按附件记录显示，其他题按作答值显示。 */
export const answerText = (q: Pick<ReviewQuestion, 'kind' | 'options' | 'maxRating' | 'attachments'>, value: unknown): string => {
  if (ATTACHMENT_KINDS.some((kind) => kind === q.kind)) {
    const attachments = q.attachments ?? [];
    if (!attachments.length) return EMPTY;
    const cleared = attachments.filter((a) => a.cleared).length;
    return `已上传（${attachments.length} 个附件${cleared ? `，${cleared} 个已清理` : ''}）`;
  }
  if (value === null || value === undefined || value === '') return EMPTY;
  if (Array.isArray(value)) {
    if (value.length === 0) return EMPTY;
    return value.map((v) => (typeof v === 'object' && v !== null ? JSON.stringify(v) : optionLabel(q.options, v))).join('、');
  }
  if (q.kind === 'rating') return q.maxRating ? `${value}/${q.maxRating}` : String(value);
  if (typeof value === 'object') return JSON.stringify(value);
  if (q.kind === 'single' || q.kind === 'multi') return optionLabel(q.options, value);
  return String(value);
};

/** 分数显示：空值为“—” */
export const scoreText = (v: string | number | null | undefined): string => (v === null || v === undefined || v === '' ? '—' : String(v));

/** 判定分校验：0 到分值、最多 2 位小数。通过返回空串，否则返回提示 */
export const validateJudged = (judged: number | null | undefined, max: number | string): string => {
  if (judged === null || judged === undefined) return '';
  if (typeof judged !== 'number' || Number.isNaN(judged)) return '请输入数字';
  if (judged < 0) return '不能小于 0';
  if (judged > Number(max)) return `不能超过分值 ${max}`;
  if (Math.round(judged * 100) / 100 !== judged) return '最多 2 位小数';
  return '';
};

const norm = (v: unknown): number | null => (v === null || v === undefined || v === '' ? null : Number(v));

/** 由题目当前的 CK 层初始化编辑状态 */
export const initEdit = (q: ReviewQuestion): QuestionEdit => ({
  judged: norm(q.ck?.judged),
  comment: q.ck?.comment ?? '',
  value: q.ck?.value !== undefined && q.ck?.value !== null ? q.ck.value : (q.visitor?.value ?? null),
  valueDirty: false
});

/** 题目是否可编辑：未被跳过，且当前不是 QC 步骤 */
export const editable = (q: ReviewQuestion, isQcStep: boolean): boolean => !isQcStep && !q.skipped && (q.scoreSource === 'visitor' || q.needsJudge);

const sameValue = (a: unknown, b: unknown) => JSON.stringify(a ?? null) === JSON.stringify(b ?? null);

/** 某题相对已保存状态是否有改动 */
export const isDirty = (q: ReviewQuestion, e: QuestionEdit | undefined): boolean => {
  if (!e) return false;
  if (e.valueDirty && q.scoreSource === 'visitor') {
    const base = q.ck?.value !== undefined && q.ck?.value !== null ? q.ck.value : (q.visitor?.value ?? null);
    if (!sameValue(e.value, base)) return true;
  }
  // 已有判定分不能清空：清空不算改动（由 firstEditError 提示）
  if (q.scoreSource !== 'visitor' && e.judged !== null && e.judged !== norm(q.ck?.judged)) return true;
  return (e.comment ?? '') !== (q.ck?.comment ?? '');
};

/** 计算需要提交的改动集合（只含改动过的、可编辑的题） */
export const changedItems = (questions: ReviewQuestion[], edits: Record<string, QuestionEdit>, isQcStep: boolean): JudgementItem[] => {
  const items: JudgementItem[] = [];
  for (const q of questions) {
    if (!editable(q, isQcStep)) continue;
    const e = edits[q.questionKey];
    if (!isDirty(q, e)) continue;
    items.push({
      questionKey: q.questionKey,
      judged: q.scoreSource === 'visitor' ? null : (e.judged ?? norm(q.ck?.judged)),
      // 只改备注时带上已有的 CK 值，后端保留原值
      value: q.scoreSource === 'visitor' ? (e.valueDirty ? e.value : (q.ck?.value ?? null)) : null,
      comment: (e.comment ?? '').trim()
    });
  }
  return items;
};

/** 改动集合里的第一条校验错误，没有则返回空串 */
export const firstEditError = (questions: ReviewQuestion[], edits: Record<string, QuestionEdit>, isQcStep: boolean): string => {
  for (const q of questions) {
    if (!editable(q, isQcStep) || q.scoreSource === 'visitor') continue;
    if (edits[q.questionKey]?.judged === null && norm(q.ck?.judged) !== null) return `「${q.title}」判定分不能清空`;
    const msg = validateJudged(edits[q.questionKey]?.judged, q.score);
    if (msg) return `「${q.title}」判定分${msg}`;
  }
  return '';
};

export type StepState = 'done' | 'current' | 'todo';

/** 步骤条状态：当前步骤之前为已完成 */
export const stepStates = (steps: StepOption[], current: string | null | undefined): Array<StepOption & { state: StepState }> => {
  const idx = steps.findIndex((s) => s.key === current);
  return steps.map((s, i) => ({ ...s, state: idx < 0 ? 'todo' : i < idx ? 'done' : i === idx ? 'current' : 'todo' }));
};

/** 下一步名称：最后一步之后是放行 */
export const nextStepName = (steps: StepOption[], current: string | null | undefined): string => {
  const idx = steps.findIndex((s) => s.key === current);
  if (idx < 0) return '';
  return idx + 1 < steps.length ? steps[idx + 1].name : '放行';
};

export interface ModuleGroup {
  module: ModuleScore;
  questions: ReviewQuestion[];
}

/** 按模块分组，保持模块与题目的原顺序；找不到模块的题归入“其他” */
export const groupByModule = (modules: ModuleScore[], questions: ReviewQuestion[]): ModuleGroup[] => {
  const groups: ModuleGroup[] = modules.map((m) => ({ module: m, questions: questions.filter((q) => q.moduleKey === m.moduleKey) }));
  const known = new Set(modules.map((m) => m.moduleKey));
  const rest = questions.filter((q) => !known.has(q.moduleKey));
  if (rest.length) groups.push({ module: { moduleKey: '__other', title: '其他', skipped: false }, questions: rest });
  return groups;
};

export type MediaKind = 'image' | 'audio' | 'video' | 'file';

/** 附件类型归类 */
export const mediaKind = (contentType: string | undefined): MediaKind => {
  const t = (contentType ?? '').toLowerCase();
  if (t.startsWith('image/')) return 'image';
  if (t.startsWith('audio/')) return 'audio';
  if (t.startsWith('video/')) return 'video';
  return 'file';
};

/** 预览地址是否需要带令牌取（以 / 开头且不是 // 协议相对地址） */
export const needsAuthFetch = (url: string): boolean => url.startsWith('/') && !url.startsWith('//');

/** 抽样标记的显示文字 */
export const qcLabel = (sampled: boolean): string => (sampled ? '抽中，需逐个审核' : '未抽中');

/** 录音时长显示 mm:ss；空值或非法值为“—” */
export const formatDuration = (sec: number | null | undefined): string => {
  if (sec === null || sec === undefined || !Number.isFinite(sec) || sec < 0) return '—';
  const total = Math.round(sec);
  return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
};

/** 是否有口述记录 */
export const hasDictations = (q: { dictations?: ReviewDictation[] | null }): boolean => (q.dictations?.length ?? 0) > 0;

const DICT_STATUS: Record<string, { label: string; type: 'info' | 'primary' | 'success' | 'danger' }> = {
  transcribing: { label: '转写中', type: 'primary' },
  done: { label: '已完成', type: 'success' },
  failed: { label: '转写失败', type: 'danger' },
  cleared: { label: '已清理', type: 'info' }
};

/** 口述状态标签；缺失状态按已完成处理（兼容旧数据） */
export const dictationStatus = (status: string | null | undefined) => DICT_STATUS[status || 'done'] ?? { label: String(status), type: 'info' as const };

/** 口述是否已完成（只有已完成才有文本与录音） */
export const dictationDone = (status: string | null | undefined): boolean => !status || status === 'done';
