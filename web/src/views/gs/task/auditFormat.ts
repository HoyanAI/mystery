import { PRICE_ADJUST_STATUS, TASK_STATUS } from './status';

const FIELD_LABELS: Record<string, string> = {
  status: '状态',
  finalPrice: '最终单价',
  basePrice: '基准价',
  oldPrice: '原价',
  newPrice: '新单价',
  ratio: '上调比例',
  visitorId: '承接人',
  currentStep: '当前步骤',
  cancelReason: '取消原因',
  reason: '原因',
  adjustId: '调价记录'
};

const label = (map: Record<string, { label: string }>, v: unknown) => (typeof v === 'string' && map[v] ? map[v].label : undefined);

const show = (key: string, v: unknown): string => {
  if (v === null || v === undefined || v === '') return '空';
  if (key === 'status') return label(TASK_STATUS, v) ?? label(PRICE_ADJUST_STATUS, v) ?? String(v);
  if (key === 'ratio') return v + '%';
  return typeof v === 'object' ? JSON.stringify(v) : String(v);
};

const parse = (text: unknown): { ok: boolean; value?: unknown } => {
  if (text === null || text === undefined || text === '') return { ok: true, value: undefined };
  if (typeof text !== 'string') return { ok: true, value: text };
  try {
    return { ok: true, value: JSON.parse(text) };
  } catch {
    return { ok: false };
  }
};

/**
 * 审计日志的变更展示：把前后 JSON 文本解析后逐字段输出“字段：旧值 → 新值”（相同字段值不变的跳过）；
 * 任一侧解析失败或不是对象时，原样显示“旧 → 新”。
 */
export const formatChanges = (before: unknown, after: unknown): string[] => {
  const b = parse(before);
  const a = parse(after);
  const isObj = (x: { ok: boolean; value?: unknown }) => x.ok && (x.value === undefined || (typeof x.value === 'object' && x.value !== null && !Array.isArray(x.value)));
  if (!isObj(b) || !isObj(a)) {
    return [String(before ?? '') || '空', '→', String(after ?? '') || '空'].join(' ').split('\n');
  }
  const bo = (b.value ?? {}) as Record<string, unknown>;
  const ao = (a.value ?? {}) as Record<string, unknown>;
  const keys = [...new Set([...Object.keys(bo), ...Object.keys(ao)])];
  const lines = keys
    .filter((k) => JSON.stringify(bo[k]) !== JSON.stringify(ao[k]))
    .map((k) => (FIELD_LABELS[k] ?? k) + '：' + show(k, bo[k]) + ' → ' + show(k, ao[k]));
  return lines.length ? lines : ['—'];
};
