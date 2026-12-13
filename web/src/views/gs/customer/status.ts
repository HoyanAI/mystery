import { StatusMeta, statusMeta, toOptions } from '../visitor/status';

/** 账号状态：0 正常、1 停用 */
export const CUSTOMER_STATUS: Record<string, StatusMeta> = {
  '0': { label: '正常', type: 'success' },
  '1': { label: '停用', type: 'warning' }
};

/** 账号类型 */
export const ACCOUNT_KIND: Record<string, string> = {
  main: '总账号',
  sub: '子账号'
};

/** 门店授权方式 */
export const AUTH_MODE: Record<string, string> = {
  add: '追加',
  remove: '移除',
  replace: '覆盖'
};

export const flagText = (value?: string) => (value === '1' ? '是' : '否');

export const statusOptions = toOptions(CUSTOMER_STATUS);
export { statusMeta };
