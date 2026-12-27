import request from '@/utils/request'

const CLIENT_ID = import.meta.env.VITE_APP_CLIENT_ID as string

export type SmsScene = 'login' | 'register'

export type AuthStatus = 'registered' | 'pending' | 'verified' | 'rejected'

export interface RegisterData {
  mobile: string
  smsCode: string
  password: string
  email: string
  nickName?: string
}

export interface LoginResult {
  access_token: string
  expire_in: number
  client_id: string
}

export interface VisitorProfile {
  visitorId: string
  mobile: string
  email: string
  nickName: string
  authStatus: AuthStatus
  status: string
  realName?: string
  /** 已打码 */
  idCard?: string
  city?: string
  authRejectReason?: string
  commitmentSigned?: boolean
  /** true 时必须先通过通识考试才能提交实名 */
  examRequired?: boolean
}

const loginHeaders = { isToken: false, isEncrypt: true, repeatSubmit: false }

/** 发送短信验证码（免登录） */
export function sendSmsCode(mobile: string, scene: SmsScene) {
  return request({
    url: '/gs/m/auth/sms-code',
    method: 'post',
    headers: { isToken: false, repeatSubmit: false },
    data: { mobile, scene }
  })
}

/** 访问员注册（免登录） */
export function register(data: RegisterData) {
  return request({
    url: '/gs/m/auth/register',
    method: 'post',
    headers: { isToken: false, isEncrypt: true, repeatSubmit: false },
    data
  })
}

/** 手机号 + 密码登录 */
export function passwordLogin(mobile: string, password: string): Promise<{ data: LoginResult }> {
  return request({
    url: '/auth/login',
    method: 'post',
    headers: loginHeaders,
    data: { clientId: CLIENT_ID, grantType: 'visitor_password', mobile, password }
  })
}

/** 手机号 + 短信验证码登录 */
export function smsLogin(mobile: string, smsCode: string): Promise<{ data: LoginResult }> {
  return request({
    url: '/auth/login',
    method: 'post',
    headers: loginHeaders,
    data: { clientId: CLIENT_ID, grantType: 'visitor_sms', mobile, smsCode }
  })
}

/** 当前访问员信息 */
export function getProfile(): Promise<{ data: VisitorProfile }> {
  return request({ url: '/gs/m/profile', method: 'get' })
}

/**
 * 退出。显式传入令牌：调用方会先清掉本地登录态，避免退出请求返回 401 时再次触发退出而循环
 */
export function logout(accessToken: string) {
  return request({
    url: '/auth/logout',
    method: 'post',
    headers: { isToken: false, Authorization: `Bearer ${accessToken}` }
  })
}
