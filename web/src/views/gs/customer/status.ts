import { StatusMeta, statusMeta, toOptions } from '../visitor/status';
import type { CustomerVO } from '@/api/gs/customer/types';

/** 账号状态：0 正常、1 停用 */
export const CUSTOMER_STATUS: Record<string, StatusMeta> = {
  '0': { label: '正常', type: 'success' },
  '1': { label: '停用', type: 'info' }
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

export const permissionText = (row: Pick<CustomerVO, 'audioAllowed' | 'attachmentAllowed' | 'appealAllowed'>) => {
  const permissions: string[] = [];
  if (row.audioAllowed === '1') permissions.push('录音');
  if (row.attachmentAllowed === '1') permissions.push('附件');
  if (row.appealAllowed === '1') permissions.push('申诉');
  return permissions.join('、') || '-';
};

export const statusOptions = toOptions(CUSTOMER_STATUS);
export { statusMeta };
