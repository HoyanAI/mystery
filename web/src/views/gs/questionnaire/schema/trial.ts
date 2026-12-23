import { ContractModule, ContractQuestion } from './convert';

/** 试填时某题的原始输入 */
export interface TrialInput {
  value?: any; // eslint-disable-line @typescript-eslint/no-explicit-any
  /** 判定得分（AI 或 CK 给出）；有值时作答以判定得分为准 */
  judged?: number | null;
  /** 附件题：勾选“已上传”表示有作答 */
  uploaded?: boolean;
}

export const CHOICE_OR_RATING = ['single', 'multi', 'rating'];

export const ratingControl = (q: ContractQuestion): 'slider' | 'stars' | 'number' =>
  q.type === 'slider' ? 'slider' : (q.gs.maxRating ?? 5) <= 10 ? 'stars' : 'number';

/** 需要手填判定得分的题：不是选择与评分，且计分 */
export const needsJudged = (q: ContractQuestion): boolean => !CHOICE_OR_RATING.includes(q.gs.kind) && q.gs.required && q.gs.score > 0;

export const isAttachmentKind = (kind: string): boolean => ['image', 'audio', 'video', 'document'].includes(kind);

/** 把试填输入整理成 trial 接口的 answers：只带有作答的题；判定得分用 { judged: n } */
export const buildTrialAnswers = (modules: ContractModule[], inputs: Record<string, TrialInput>): Record<string, unknown> => {
  const answers: Record<string, unknown> = {};
  modules.forEach((m) =>
    m.children.forEach((q) => {
      const inp = inputs[q.field];
      if (!inp) return;
      if (needsJudged(q) && inp.judged !== undefined && inp.judged !== null && !Number.isNaN(inp.judged)) {
        answers[q.field] = { judged: inp.judged };
        return;
      }
      const kind = q.gs.kind;
      if (isAttachmentKind(kind)) {
        if (inp.uploaded) answers[q.field] = 'uploaded';
        return;
      }
      const v = inp.value;
      if (kind === 'multi') {
        if (Array.isArray(v) && v.length) answers[q.field] = v;
      } else if (kind === 'number' || kind === 'rating') {
        // 评分为 0 表示没打分（评分控件清除后得到 0），视为未作答
        if (typeof v === 'number' && !Number.isNaN(v) && !(kind === 'rating' && v === 0)) answers[q.field] = v;
      } else if (typeof v === 'string') {
        if (v.trim() !== '') answers[q.field] = v;
      }
    })
  );
  return answers;
};
