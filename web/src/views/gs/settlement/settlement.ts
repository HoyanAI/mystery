import type { StatusMeta } from '../visitor/status';
import type { BatchVisitorRow } from '@/api/gs/settlement/types';

export const SETTLEMENT_KIND: Record<string, StatusMeta> = {
  task: { label: '任务结算', type: 'primary' },
  compensation: { label: '手工补偿', type: 'warning' }
};

export const SETTLEMENT_STATUS: Record<string, StatusMeta> = {
  pending: { label: '待结算', type: 'warning' },
  exported: { label: '已出表', type: 'success' }
};

export const BRAND_TENANT_TIP_SETTLEMENT = '结算数据属于品牌租户，请先在左下角切换到品牌租户';

// 批次页路径：菜单目录 gs-settlement 下的 batch
export const BATCH_PATH = '/gs-settlement/batch';

export const COMPENSATION_MIN = 0.01;
export const COMPENSATION_MAX = 10000;
export const REASON_MAX = 200;

const toNumber = (v: unknown): number => {
  if (v === null || v === undefined || v === '') return NaN;
  return Number(v);
};

/** 金额显示：两位小数，空值显示破折号 */
export const formatAmount = (v: unknown): string => {
  const n = toNumber(v);
  return Number.isFinite(n) ? n.toFixed(2) : '—';
};

/** 合计：按分计算避免浮点误差，无法解析的值按 0 */
export const sumAmounts = (values: unknown[]): number => {
  const cents = values.reduce<number>((acc, v) => {
    const n = toNumber(v);
    return Number.isFinite(n) ? acc + Math.round(n * 100) : acc;
  }, 0);
  return cents / 100;
};

/** 按访问员汇总行算合计行 */
export const batchTotals = (rows: Pick<BatchVisitorRow, 'itemCount' | 'taskAmount' | 'compensationAmount' | 'total'>[]) => ({
  itemCount: rows.reduce((a, r) => a + (Number(r.itemCount) || 0), 0),
  taskAmount: sumAmounts(rows.map((r) => r.taskAmount)),
  compensationAmount: sumAmounts(rows.map((r) => r.compensationAmount)),
  total: sumAmounts(rows.map((r) => r.total))
});

/** 补偿金额校验：返回错误文案，合法返回空串。0.01 到 10000，最多两位小数 */
export const validateCompensationAmount = (v: unknown): string => {
  const n = toNumber(v);
  if (!Number.isFinite(n)) return '请输入金额';
  if (n < COMPENSATION_MIN) return '金额不能小于 0.01';
  if (n > COMPENSATION_MAX) return '金额不能超过 10000';
  if (Math.abs(n * 100 - Math.round(n * 100)) > 1e-6) return '金额最多两位小数';
  return '';
};

/** 补偿原因校验：必填，不超过 200 字 */
export const validateReason = (v: unknown): string => {
  const s = typeof v === 'string' ? v.trim() : '';
  if (!s) return '请填写补偿原因';
  if (s.length > REASON_MAX) return '原因不能超过 200 字';
  return '';
};

/** 多行原因按换行拆分，去掉空行 */
export const splitReasons = (msg: string | null | undefined): string[] =>
  String(msg ?? '')
    .split(/\r?\n/)
    .map((s) => s.trim())
    .filter(Boolean);

/** 生成工资表确认文案 */
export const batchConfirmText = (count: number, amount: unknown, roundName?: string, visitorCount?: number): string =>
  `将把${roundName ? '轮次"' + roundName + '"的' : '全部'} ${count} 条待结算条目（${visitorCount === undefined ? '' : '涉及 ' + visitorCount + ' 位访问员，'}合计 ${formatAmount(amount)} 元）生成工资表，生成后条目变为已出表。确认吗？`;
