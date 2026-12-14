import { AUTH_STATUS, StatusMeta, statusMeta, toOptions } from '../visitor/status';

/** 邀请状态 */
export const INVITATION_STATUS: Record<string, StatusMeta> = {
  sent: { label: '已发出', type: 'primary' },
  accepted: { label: '已接受', type: 'success' },
  rejected: { label: '已拒绝', type: 'danger' },
  expired: { label: '已过期', type: 'info' },
  revoked: { label: '已撤销', type: 'info' },
  selected: { label: '已选中', type: 'success' },
  unselected: { label: '未选中', type: 'warning' }
};

/** 准入状态 */
export const ADMISSION_STATUS: Record<string, StatusMeta> = {
  true: { label: '已通过', type: 'success' },
  false: { label: '未通过', type: 'warning' }
};

export const admissionMeta = (passed: boolean): StatusMeta => ADMISSION_STATUS[String(!!passed)];

export const authStatusOptions = toOptions(AUTH_STATUS);

/** 候选人可勾选：未触犯重复限制 */
export const canInvite = (c: { repeatBlocked?: boolean }): boolean => !c.repeatBlocked;

/** 已接受的邀请可确认为承接人 */
export const canSelectInvitation = (status: string): boolean => status === 'accepted';

/** 已发出、已接受的邀请可撤销 */
export const canRevokeInvitation = (status: string): boolean => status === 'sent' || status === 'accepted';

export { AUTH_STATUS, statusMeta };
