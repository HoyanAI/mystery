import request from '@/utils/request'

const CLIENT_ID = import.meta.env.VITE_APP_CLIENT_ID as string

export interface LoginData {
  username: string
  password: string
  tenantId?: string
  tenantCode?: string
  code?: string
  uuid?: string
}

export function login(data: LoginData) {
  return request({
    url: '/auth/login',
    method: 'post',
    headers: {
      isToken: false,
      isEncrypt: true,
      repeatSubmit: false
    },
    data: {
      ...data,
      clientId: CLIENT_ID,
      grantType: 'password'
    }
  })
}

export function logout() {
  return request({ url: '/auth/logout', method: 'post' })
}

export function getUserInfo() {
  return request({ url: '/system/user/getInfo', method: 'get' })
}

export function getTenantList() {
  return request({
    url: '/auth/tenant/list',
    method: 'get',
    headers: { isToken: false }
  })
}

export function getCodeImg() {
  return request({
    url: '/auth/code',
    method: 'get',
    headers: { isToken: false },
    timeout: 20000
  })
}

/**
 * 企微 / 钉钉 / 飞书 H5 容器内免登：用 code 换 LoginVo
 * （企微走 OAuth2 重定向，回传 state；钉钉/飞书走 SDK，无 state）
 */
export function ssoSilentLogin(data: { platform: string; code: string; state?: string }) {
  return request({
    url: '/auth/sso/silent-login',
    method: 'post',
    headers: { isToken: false },
    data
  })
}

/**
 * 企微 H5 网页授权(OAuth2)跳转链接：服务端用租户配置拼好 authorize URL，前端整页跳转
 */
export function ssoAuthorizeUrl(params: { platform: string; redirect: string }) {
  return request({
    url: '/auth/sso/authorize-url',
    method: 'get',
    headers: { isToken: false },
    params
  })
}

/**
 * 企微 wx.config / 飞书 h5sdk.config 注入所需的服务端签名
 * （钉钉 dd.runtime SDK 不需要，故无 dingtalk 分支）
 */
export function ssoJsapiConfig(params: { platform: string; url: string }) {
  return request({
    url: '/auth/sso/jsapi-config',
    method: 'get',
    headers: { isToken: false },
    params
  })
}
