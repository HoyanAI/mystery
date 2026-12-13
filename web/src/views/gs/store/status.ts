import { StatusMeta, statusMeta, toOptions } from '../visitor/status';

/** 门店状态：0 启用、1 停用 */
export const STORE_STATUS: Record<string, StatusMeta> = {
  '0': { label: '启用', type: 'success' },
  '1': { label: '停用', type: 'warning' }
};

export const statusOptions = toOptions(STORE_STATUS);
export { statusMeta };
