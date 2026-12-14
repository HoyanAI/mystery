import request from '@/utils/request'

export type SettlementKind = 'task' | 'compensation'
export type SettlementStatus = 'pending' | 'exported'

export interface SettlementItemVo {
  itemId: number | string
  brandName: string
  storeName: string
  roundName: string
  /** 金额，字符串数值 */
  amount: string
  /** 补偿原因 */
  reason?: string | null
  kind: SettlementKind
  status: SettlementStatus
  exportedTime?: string | null
  createTime: string
}

export interface SettlementVo {
  pendingTotal: string
  exportedTotal: string
  items: SettlementItemVo[]
}

export function getSettlements() {
  return request({ url: '/gs/m/settlements', method: 'get' })
}
