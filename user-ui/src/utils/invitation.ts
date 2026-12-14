import type { InvitationStatus, InvitationVo } from '@/api/invitation'

export const INVITATION_STATUS_TEXT: Record<InvitationStatus, string> = {
  sent: '待回复',
  accepted: '已接受',
  rejected: '已拒绝',
  expired: '已过期',
  revoked: '已撤销',
  selected: '已选中',
  unselected: '未选中'
}

export type InvitationTagType = 'primary' | 'success' | 'warning' | 'danger' | 'default'

export const INVITATION_STATUS_TAG: Record<InvitationStatus, InvitationTagType> = {
  sent: 'warning',
  accepted: 'primary',
  rejected: 'default',
  expired: 'default',
  revoked: 'default',
  selected: 'success',
  unselected: 'default'
}

export function invitationStatusText(status: string): string {
  return INVITATION_STATUS_TEXT[status as InvitationStatus] || status
}

export function invitationStatusTag(status: string): InvitationTagType {
  return INVITATION_STATUS_TAG[status as InvitationStatus] || 'default'
}

/** 解析 "yyyy-MM-dd HH:mm:ss"（兼容 iOS Safari）为毫秒时间戳，无法解析返回 NaN */
export function parseTime(text?: string): number {
  if (!text) return NaN
  return new Date(text.replace(/-/g, '/').replace('T', ' ')).getTime()
}

/** 是否已过期（无过期时间视为未过期） */
export function isExpired(expireTime: string | undefined, now: number = Date.now()): boolean {
  const t = parseTime(expireTime)
  return !Number.isNaN(t) && t <= now
}

/** 是否可接受或拒绝：状态为待回复且未过期 */
export function canRespond(inv: Pick<InvitationVo, 'status' | 'expireTime'>, now: number = Date.now()): boolean {
  return inv.status === 'sent' && !isExpired(inv.expireTime, now)
}

export const HOUR_MS = 3600 * 1000

/** 剩余毫秒，无法解析返回 null */
export function remainingMs(expireTime: string | undefined, now: number = Date.now()): number | null {
  const t = parseTime(expireTime)
  return Number.isNaN(t) ? null : t - now
}

/** 过期倒计时文字；已过期返回“已过期” */
export function countdownText(expireTime: string | undefined, now: number = Date.now()): string {
  const ms = remainingMs(expireTime, now)
  if (ms === null) return ''
  if (ms <= 0) return '已过期'
  const minutes = Math.floor(ms / 60000)
  const days = Math.floor(minutes / 1440)
  const hours = Math.floor((minutes % 1440) / 60)
  const mins = minutes % 60
  if (days > 0) return `剩余 ${days} 天 ${hours} 小时`
  if (hours > 0) return `剩余 ${hours} 小时 ${mins} 分`
  return `剩余 ${Math.max(mins, 1)} 分钟`
}

/** 剩余不足 1 小时（且未过期）标红 */
export function isUrgent(expireTime: string | undefined, now: number = Date.now()): boolean {
  const ms = remainingMs(expireTime, now)
  return ms !== null && ms > 0 && ms < HOUR_MS
}
