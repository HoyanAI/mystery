import request from '@/utils/request'

export type InvitationStatus =
  | 'sent'
  | 'accepted'
  | 'rejected'
  | 'expired'
  | 'revoked'
  | 'selected'
  | 'unselected'

export interface InvitationVo {
  invitationId: number | string
  status: InvitationStatus
  tenantName: string
  storeName: string
  storeAddress: string
  city: string
  /** 单价，字符串数值 */
  finalPrice: string
  roundId?: number | string
  roundName: string
  startDate: string
  endDate: string
  sentTime: string
  expireTime: string
  respondTime?: string
}

/** 我的邀请，可按状态筛选 */
export function listInvitations(status?: InvitationStatus) {
  return request({
    url: '/gs/m/invitations',
    method: 'get',
    params: status ? { status } : {}
  })
}

/** 接受邀请 */
export function acceptInvitation(id: number | string) {
  return request({ url: `/gs/m/invitations/${id}/accept`, method: 'post', headers: { repeatSubmit: false } })
}

/** 拒绝邀请 */
export function rejectInvitation(id: number | string) {
  return request({ url: `/gs/m/invitations/${id}/reject`, method: 'post', headers: { repeatSubmit: false } })
}
