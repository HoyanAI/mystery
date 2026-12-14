/** 比率显示：百分数，空值为“—”，保留 2 位小数并去掉多余的 0 */
export const rateText = (v: number | string | null | undefined): string => {
  if (v === null || v === undefined || v === '') return '—';
  const n = Number(v);
  if (!Number.isFinite(n)) return '—';
  return Math.round(n * 100) / 100 + '%';
};

/** 进度条百分比：限制在 0–100，空值为 0 */
export const ratePercent = (v: number | string | null | undefined): number => {
  const n = Number(v);
  if (v === null || v === undefined || v === '' || !Number.isFinite(n)) return 0;
  return Math.min(100, Math.max(0, n));
};

/** 分数显示：空值为“—” */
export const scoreText = (v: number | string | null | undefined): string => (v === null || v === undefined || v === '' ? '—' : String(v));

/** 合格标签 */
export const passMeta = (passed: boolean | null | undefined): { label: string; type: 'success' | 'danger' | 'info' } => {
  if (passed === true) return { label: '合格', type: 'success' };
  if (passed === false) return { label: '不合格', type: 'danger' };
  return { label: '—', type: 'info' };
};

/** 模块得分条的颜色：按得分占满分的比例，传入总分未知时按 100 */
export const moduleBarPercent = (score: number | string | null | undefined, full = 100): number => {
  const n = Number(score);
  if (score === null || score === undefined || score === '' || !Number.isFinite(n) || full <= 0) return 0;
  return Math.min(100, Math.max(0, (n / full) * 100));
};

export type FileKind = 'pdf' | 'image' | 'audio' | 'video' | 'other';

/** 文件类型判断：优先看 contentType，其次看扩展名 */
export const fileKind = (contentType: string | undefined, fileName?: string): FileKind => {
  const t = (contentType ?? '').toLowerCase();
  const ext = (fileName ?? '').toLowerCase().split('.').pop() ?? '';
  if (t === 'application/pdf' || ext === 'pdf') return 'pdf';
  if (t.startsWith('image/')) return 'image';
  if (t.startsWith('audio/')) return 'audio';
  if (t.startsWith('video/')) return 'video';
  return 'other';
};

/** 预览地址是否需要带令牌取（以 / 开头且不是 // 协议相对地址） */
export const needsAuthFetch = (url: string): boolean => url.startsWith('/') && !url.startsWith('//');

export const UPLOAD_EXTS = ['pdf', 'docx', 'xlsx', 'pptx', 'jpg', 'jpeg', 'png'];
export const UPLOAD_ACCEPT = UPLOAD_EXTS.map((e) => '.' + e).join(',');
export const UPLOAD_MAX_BYTES = 50 * 1024 * 1024;

/** 上传前校验：通过返回空串，否则返回提示 */
export const validateUpload = (file: { name: string; size: number } | null | undefined, title: string): string => {
  if (!title || !title.trim()) return '请填写报告标题';
  if (title.trim().length > 100) return '标题最多 100 字';
  if (!file) return '请选择文件';
  const ext = file.name.toLowerCase().split('.').pop() ?? '';
  if (!file.name.includes('.') || !UPLOAD_EXTS.includes(ext)) return '只支持 pdf、docx、xlsx、pptx、jpg、png 文件';
  if (file.size <= 0) return '文件为空';
  if (file.size > UPLOAD_MAX_BYTES) return '文件不能超过 50MB';
  return '';
};

/** 上传报告状态 */
export const fileStatusMeta = (status: string): { label: string; type: 'success' | 'warning' | 'info' } => {
  if (status === 'published') return { label: '已发布', type: 'success' };
  if (status === 'withdrawn') return { label: '已撤下', type: 'warning' };
  return { label: '草稿', type: 'info' };
};

/** 文件大小显示 */
export const sizeText = (n: number | null | undefined): string => {
  if (n === null || n === undefined || !Number.isFinite(n) || n < 0) return '—';
  if (n < 1024) return n + ' B';
  if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB';
  return (n / 1024 / 1024).toFixed(1) + ' MB';
};

export const DIMENSIONS = [
  { value: 'national', label: '全国' },
  { value: 'region', label: '大区' },
  { value: 'subRegion', label: '小区' },
  { value: 'store', label: '门店' }
] as const;

export interface QuestionGroup<M extends { moduleKey: string; title: string; skipped: boolean }, Q extends { moduleKey: string }> {
  module: M | { moduleKey: string; title: string; skipped: boolean; score?: undefined };
  questions: Q[];
}

/** 按模块分组题目；找不到模块的归入“其他” */
export const groupQuestions = <M extends { moduleKey: string; title: string; skipped: boolean }, Q extends { moduleKey: string }>(
  modules: M[],
  questions: Q[]
): QuestionGroup<M, Q>[] => {
  const groups: QuestionGroup<M, Q>[] = modules.map((m) => ({ module: m, questions: questions.filter((q) => q.moduleKey === m.moduleKey) }));
  const known = new Set(modules.map((m) => m.moduleKey));
  const rest = questions.filter((q) => !known.has(q.moduleKey));
  if (rest.length) groups.push({ module: { moduleKey: '__other', title: '其他', skipped: false }, questions: rest });
  return groups;
};

/** 附件类型归类：录音标记优先 */
export const mediaKindOf = (a: { contentType?: string; fileName?: string; audio?: boolean }): FileKind => {
  if (a.audio) return 'audio';
  return fileKind(a.contentType, a.fileName);
};

/** 轮次下拉显示：名称、起止日期、已放行数 */
export const roundLabel = (r: { roundName: string; startDate?: string; endDate?: string; releasedCount?: number }): string => {
  const range = r.startDate || r.endDate ? `（${r.startDate ?? ''} ~ ${r.endDate ?? ''}）` : '';
  return `${r.roundName}${range} · 已放行 ${r.releasedCount ?? 0}`;
};

/** 题目得分显示：跳过为“—”；有分值时 x / max */
export const questionScoreText = (score: number | string | null | undefined, max: number | string | null | undefined): string => {
  const s = scoreText(score);
  if (max === null || max === undefined || max === '') return s;
  return `${s} / ${max}`;
};
