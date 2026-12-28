import { useInvitationStore } from '@/stores/invitation'
import { defineStore } from 'pinia'
import { onScopeDispose, ref } from 'vue'
import * as authApi from '@/api/auth'
import type { VisitorProfile } from '@/api/auth'

const EXAM_IDENTITY_KEY = 'exam-verified-identity'

/** 仅同一浏览器会话、同一令牌已在线核验过的身份可用于离线续考 */
function restoreExamIdentity(token: string): string | null {
  if (!token) return null
  try {
    const saved = JSON.parse(sessionStorage.getItem(EXAM_IDENTITY_KEY) || 'null')
    return saved?.token === token && typeof saved.visitorId === 'string' && saved.visitorId ? saved.visitorId : null
  } catch {
    return null
  }
}

function rememberExamIdentity(token: string, visitorId: string | null) {
  try {
    if (token && visitorId) sessionStorage.setItem(EXAM_IDENTITY_KEY, JSON.stringify({ token, visitorId }))
    else sessionStorage.removeItem(EXAM_IDENTITY_KEY)
  } catch { /* 存储不可用时仍可在当前页面作答 */ }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem('token') || '')
  const userInfo = ref<VisitorProfile | null>(null)
  const verifiedVisitorId = ref(restoreExamIdentity(token.value))
  const sessionVersion = ref(0)

  async function loginByPassword(mobile: string, password: string) {
    const res = await authApi.passwordLogin(mobile, password)
    setToken(res.data.access_token)
  }

  async function loginBySms(mobile: string, smsCode: string) {
    const res = await authApi.smsLogin(mobile, smsCode)
    setToken(res.data.access_token)
  }

  function setToken(value: string) {
    if (!value || token.value !== value) {
      sessionVersion.value++
      verifiedVisitorId.value = null
      userInfo.value = null
      rememberExamIdentity('', null)
      useInvitationStore().reset()
    }
    token.value = value
    if (value) {
      localStorage.setItem('token', value)
    } else {
      localStorage.removeItem('token')
    }
  }

  // 同源的其他标签页退出或切换账号时，本页也立即清除旧身份和考试内存。
  function syncSession(event: StorageEvent) {
    if (event.storageArea !== localStorage || (event.key !== 'token' && event.key !== null)) return
    const current = localStorage.getItem('token') || ''
    if (current !== token.value) setToken(current)
  }

  window.addEventListener('storage', syncSession)
  onScopeDispose(() => window.removeEventListener('storage', syncSession))

  async function fetchUserInfo() {
    const currentToken = token.value
    const version = sessionVersion.value
    const res = await authApi.getProfile()
    if (!currentToken || token.value !== currentToken || sessionVersion.value !== version) {
      throw new Error('登录状态已变化，请重试')
    }
    userInfo.value = res.data
    verifiedVisitorId.value = res.data.visitorId ? String(res.data.visitorId) : null
    rememberExamIdentity(currentToken, verifiedVisitorId.value)
    return userInfo.value
  }

  async function logout() {
    // 先取出令牌、清掉本地登录态，再显式带上这个令牌请求退出，服务端令牌才会失效。
    // 以前先清令牌再发请求，请求里没有令牌，服务端令牌在到期前仍然有效
    const current = token.value
    setToken('')
    if (current) {
      await authApi.logout(current).catch(() => {})
    }
  }

  return { token, userInfo, verifiedVisitorId, sessionVersion, loginByPassword, loginBySms, setToken, fetchUserInfo, logout }
})
