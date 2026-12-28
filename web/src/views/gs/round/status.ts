import { StatusMeta, statusMeta, toOptions } from '../visitor/status';

/** 轮次状态 */
export const ROUND_STATUS: Record<string, StatusMeta> = {
  draft: { label: '草稿', type: 'info' },
  running: { label: '执行中', type: 'primary' },
  closing: { label: '收尾中', type: 'primary' },
  finished: { label: '已完结', type: 'success' }
};

export const roundStatusOptions = toOptions(ROUND_STATUS);
export { statusMeta };
