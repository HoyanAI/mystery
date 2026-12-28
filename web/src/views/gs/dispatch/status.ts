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

/** 本轮考试进度；没有配置考试时为空 */
const EXAM_STATUS: Record<string, StatusMeta> = {
  todo: { label: '未考', type: 'info' },
  doing: { label: '考试中', type: 'primary' },
  reusable: { label: '可免考', type: 'success' },
  failed: { label: '未通过', type: 'warning' },
  exhausted: { label: '次数已用完', type: 'danger' },
  passed: { label: '已通过', type: 'success' }
};

export const examMeta = (status?: string | null, attempts?: number): StatusMeta | undefined => {
  if (!status) return undefined;
  const meta = EXAM_STATUS[status];
  if (!meta) return { label: status, type: 'info' };
  return status === 'failed' && attempts ? { ...meta, label: meta.label + '（已考 ' + attempts + ' 次）' } : meta;
};

/** 准入来源：exam 考试通过，manual 前台标记 */
export const ADMISSION_SOURCE: Record<string, string> = { exam: '考试通过', manual: '前台标记' };
export const admissionSourceLabel = (source?: string | null): string => (source ? ADMISSION_SOURCE[source] ?? source : '');

export const authStatusOptions = toOptions(AUTH_STATUS);

/** 候选人可勾选：未触犯重复限制 */
export const canInvite = (c: { repeatBlocked?: boolean }): boolean => !c.repeatBlocked;

/** 已接受的邀请可确认为承接人 */
export const canSelectInvitation = (status: string): boolean => status === 'accepted';

/** 已发出、已接受的邀请可撤销 */
export const canRevokeInvitation = (status: string): boolean => status === 'sent' || status === 'accepted';

export { AUTH_STATUS, statusMeta };
