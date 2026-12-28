import { StatusMeta, statusMeta, toOptions } from '../visitor/status';

/** 单店任务状态 */
export const TASK_STATUS: Record<string, StatusMeta> = {
  unassigned: { label: '待分配', type: 'warning' },
  gated: { label: '待准入', type: 'warning' },
  ready: { label: '待执行', type: 'warning' },
  doing: { label: '执行中', type: 'primary' },
  scoring: { label: '评分中', type: 'primary' },
  rescoring: { label: '待重评', type: 'warning' },
  qc: { label: '待 QC', type: 'warning' },
  returned: { label: '待补正', type: 'warning' },
  released: { label: '已放行', type: 'success' },
  cancelled: { label: '已取消', type: 'info' }
};

/** 调价记录状态 */
export const PRICE_ADJUST_STATUS: Record<string, StatusMeta> = {
  approved: { label: '已生效', type: 'success' },
  pending: { label: '待审批', type: 'warning' },
  rejected: { label: '已驳回', type: 'danger' }
};

export const taskStatusOptions = toOptions(TASK_STATUS);

/** 放行前的任务可取消 */
export const canCancel = (status: string) => !['released', 'cancelled'].includes(status);
/** 已有承接或待执行的任务可撤回 */
export const canWithdraw = (status: string) => ['gated', 'ready', 'doing'].includes(status);

/** 上调比例（相对基准价的百分比，保留两位）；基准价非正时为 0 */
export const priceRatio = (basePrice: number, newPrice: number): number => {
  if (!(basePrice > 0) || !Number.isFinite(newPrice)) return 0;
  return Math.round(((newPrice - basePrice) / basePrice) * 10000) / 100;
};

export { statusMeta };
