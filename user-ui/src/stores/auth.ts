import { useInvitationStore } from '@/stores/invitation'
import { defineStore } from 'pinia'
import { ref } from 'vue'
import * as authApi from '@/api/auth'
import type { VisitorProfile } from '@/api/auth'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem('token') || '')
  const userInfo = ref<VisitorProfile | null>(null)

  async function loginByPassword(mobile: string, password: string) {
    const res = await authApi.passwordLogin(mobile, password)
    setToken(res.data.access_token)
  }

  async function loginBySms(mobile: string, smsCode: string) {
    const res = await authApi.smsLogin(mobile, smsCode)
    setToken(res.data.access_token)
  }

  function setToken(value: string) {
    token.value = value
    if (value) {
      localStorage.setItem('token', value)
    } else {
      localStorage.removeItem('token')
    }
  }

  async function fetchUserInfo() {
    const res = await authApi.getProfile()
    userInfo.value = res.data
    return userInfo.value
  }

  async function logout() {
    // 先取出令牌、清掉本地登录态，再显式带上这个令牌请求退出，服务端令牌才会失效。
    // 以前先清令牌再发请求，请求里没有令牌，服务端令牌在到期前仍然有效
    const current = token.value
    token.value = ''
    userInfo.value = null
    localStorage.removeItem('token')
    useInvitationStore().reset()
    if (current) {
      await authApi.logout(current).catch(() => {})
    }
  }

  return { token, userInfo, loginByPassword, loginBySms, setToken, fetchUserInfo, logout }
})
