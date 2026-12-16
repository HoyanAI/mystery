import { StatusMeta, toOptions } from '../visitor/status';

/** 邮件发送状态 */
export const MAIL_STATUS: Record<string, StatusMeta> = {
  sent: { label: '已发送', type: 'success' },
  mocked: { label: '模拟发送（未真实发出）', type: 'warning' },
  failed: { label: '发送失败', type: 'danger' }
};

export const mailStatusOptions = toOptions(MAIL_STATUS);

/** 业务类型 */
export const MAIL_BIZ_TYPE: Record<string, string> = {
  invitation: '邀请',
  task: '任务通知',
  reminder: '执行提醒',
  appeal: '申诉'
};

export const bizTypeLabel = (v?: string): string => (v && MAIL_BIZ_TYPE[v]) || v || '-';
