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

/** 真实姓名 2 到 20 字 */
export function isRealName(value: string) {
  const v = value.trim()
  return v.length >= 2 && v.length <= 20
}

const ID_CARD_WEIGHTS = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2]
const ID_CARD_CHECK_CODES = ['1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2']

/** 18 位身份证号：格式、出生日期与校验位；末位 X 不分大小写 */
export function isIdCard(value: string) {
  if (!/^[1-9]\d{5}(19|20)\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])\d{3}[\dXx]$/.test(value)) return false
  const y = Number(value.slice(6, 10))
  const m = Number(value.slice(10, 12))
  const d = Number(value.slice(12, 14))
  const date = new Date(y, m - 1, d)
  if (date.getFullYear() !== y || date.getMonth() !== m - 1 || date.getDate() !== d) return false
  let sum = 0
  for (let i = 0; i < 17; i++) sum += Number(value[i]) * ID_CARD_WEIGHTS[i]
  return ID_CARD_CHECK_CODES[sum % 11] === value[17].toUpperCase()
}
