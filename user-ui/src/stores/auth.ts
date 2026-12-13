import { defineStore } from 'pinia'
import { ref } from 'vue'
import * as authApi from '@/api/auth'
import type { LoginData } from '@/api/auth'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem('token') || '')
  const userInfo = ref<any>(null)

  async function login(data: LoginData) {
    const res = await authApi.login(data)
    setToken(res.data.access_token)
  }

  /** 直接写回 token（SSO 免登已自行换过 token，无需再走 password 流程） */
  function setToken(value: string) {
    token.value = value
    if (value) {
      localStorage.setItem('token', value)
    } else {
      localStorage.removeItem('token')
    }
  }

  async function fetchUserInfo() {
    const res = await authApi.getUserInfo()
    userInfo.value = res.data
    return userInfo.value
  }

  function logout() {
    const hadToken = !!token.value
    token.value = ''
    userInfo.value = null
    localStorage.removeItem('token')
    if (hadToken) {
      authApi.logout().catch(() => {})
    }
  }

  return { token, userInfo, login, setToken, fetchUserInfo, logout }
})
