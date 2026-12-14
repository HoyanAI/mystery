import type { SettlementItemVo, SettlementStatus } from '@/api/settlement'

export type IncomeFilter = 'all' | SettlementStatus

/** 金额字符串转分（整数），避免浮点误差；无法解析按 0 */
export function toCents(amount: string | number | null | undefined): number {
  if (amount === null || amount === undefined || amount === '') return 0
  const n = Number(amount)
  if (!Number.isFinite(n)) return 0
  return Math.round(n * 100)
}

/** 格式化为带千分位、两位小数的金额文字，如 1,234.50 */
export function formatAmount(amount: string | number | null | undefined): string {
  const cents = toCents(amount)
  const sign = cents < 0 ? '-' : ''
  const abs = Math.abs(cents)
  const yuan = Math.floor(abs / 100).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  return `${sign}${yuan}.${String(abs % 100).padStart(2, '0')}`
}

/** 带符号的金额文字，如 ¥1,234.50 */
export function formatMoney(amount: string | number | null | undefined): string {
  const text = formatAmount(amount)
  return text.startsWith('-') ? `-¥${text.slice(1)}` : `¥${text}`
}

export function filterItems<T extends Pick<SettlementItemVo, 'status'>>(items: T[], filter: IncomeFilter): T[] {
  return filter === 'all' ? items : items.filter(i => i.status === filter)
}

/** 合计（元，两位小数字符串） */
export function sumAmount(items: Pick<SettlementItemVo, 'amount'>[]): string {
  const cents = items.reduce((s, i) => s + toCents(i.amount), 0)
  return (cents / 100).toFixed(2)
}

export function hasPending(pendingAmount: string | number | null | undefined): boolean {
  return toCents(pendingAmount) > 0
}

export function statusText(status: string): string {
  return status === 'pending' ? '待结算' : status === 'exported' ? '已出表' : status
}

export function statusTag(status: string): 'warning' | 'success' | 'default' {
  return status === 'pending' ? 'warning' : status === 'exported' ? 'success' : 'default'
}

/** 列表里显示的时间：已出表显示出表时间，否则显示创建时间 */
export function itemTime(item: Pick<SettlementItemVo, 'status' | 'exportedTime' | 'createTime'>): string {
  return item.status === 'exported' && item.exportedTime ? `出表 ${item.exportedTime}` : item.createTime
}
