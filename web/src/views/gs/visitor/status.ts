export type TagType = 'primary' | 'success' | 'warning' | 'info' | 'danger';

export interface StatusMeta {
  label: string;
  type: TagType;
}

/** 认证状态 */
export const AUTH_STATUS: Record<string, StatusMeta> = {
  registered: { label: '已注册', type: 'info' },
  pending: { label: '待审核', type: 'warning' },
  verified: { label: '已认证', type: 'success' },
  rejected: { label: '已驳回', type: 'danger' }
};

/** 账号状态：0 正常、1 停用、2 已拉黑 */
export const ACCOUNT_STATUS: Record<string, StatusMeta> = {
  '0': { label: '正常', type: 'success' },
  '1': { label: '停用', type: 'info' },
  '2': { label: '已拉黑', type: 'danger' }
};

/** 黑名单状态：0 生效、1 已解除 */
export const BLACKLIST_STATUS: Record<string, StatusMeta> = {
  '0': { label: '生效', type: 'danger' },
  '1': { label: '已解除', type: 'info' }
};

export const statusMeta = (map: Record<string, StatusMeta>, value?: string): StatusMeta =>
  (value !== undefined && map[value]) || { label: value || '-', type: 'info' };

export const toOptions = (map: Record<string, StatusMeta>) => Object.entries(map).map(([value, m]) => ({ value, label: m.label }));

/** 仅用于显示身份证号，保留前三后四位和原长度。 */
export const maskIdCard = (value?: string | null): string => {
  if (!value) return '-';
  if (value.length <= 7) return '*'.repeat(value.length);
  return `${value.slice(0, 3)}${'*'.repeat(value.length - 7)}${value.slice(-4)}`;
};

const ID_CARD_WEIGHTS = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2];
const ID_CARD_CHECK_CODES = ['1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'];

/** 18 位身份证号：格式、出生日期与校验位；末位 X 不分大小写 */
export const isIdCard = (value: string): boolean => {
  if (!/^[1-9]\d{5}(19|20)\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])\d{3}[\dXx]$/.test(value)) return false;
  const y = Number(value.slice(6, 10));
  const m = Number(value.slice(10, 12));
  const d = Number(value.slice(12, 14));
  const date = new Date(y, m - 1, d);
  if (date.getFullYear() !== y || date.getMonth() !== m - 1 || date.getDate() !== d) return false;
  let sum = 0;
  for (let i = 0; i < 17; i++) sum += Number(value[i]) * ID_CARD_WEIGHTS[i];
  return ID_CARD_CHECK_CODES[sum % 11] === value[17].toUpperCase();
};

/** 必填原因校验：纯空白视为未填 */
export const reasonRule = (message: string) => ({
  validator: (_rule: unknown, value: string, callback: (e?: Error) => void) => callback(value && value.trim() ? undefined : new Error(message)),
  trigger: 'blur'
});
