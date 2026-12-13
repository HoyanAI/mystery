export const MOBILE_REG = /^1\d{10}$/
export const EMAIL_REG = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export function isMobile(value: string) {
  return MOBILE_REG.test(value)
}

export function isEmail(value: string) {
  return EMAIL_REG.test(value)
}

/** 密码 6 到 20 位 */
export function isPassword(value: string) {
  return value.length >= 6 && value.length <= 20
}

/** 手机号中间四位打码：138****1234 */
export function maskMobile(value?: string) {
  if (!value) return '—'
  return value.length === 11 ? `${value.slice(0, 3)}****${value.slice(7)}` : value
}
