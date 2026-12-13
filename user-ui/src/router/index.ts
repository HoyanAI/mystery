import { createRouter, createWebHashHistory, RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/pages/login/index.vue'),
    meta: { title: '登录', noAuth: true }
  },
  {
    path: '/silent',
    name: 'SilentLogin',
    component: () => import('@/pages/auth/SilentLogin.vue'),
    meta: { title: '正在免登', noAuth: true }
  },
  {
    path: '/',
    name: 'Home',
    component: () => import('@/pages/home/index.vue'),
    meta: { title: '首页' }
  },
  {
    path: '/profile',
    name: 'Profile',
    component: () => import('@/pages/profile/index.vue'),
    meta: { title: '个人中心' }
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/'
  }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

const ENTRY_VERSION = '20260618'

/**
 * SSO 容器 UA 识别。命中表示页面跑在企微 / 钉钉 / 飞书内嵌浏览器里，
 * 守卫会优先把无 token 的用户导到 /silent?platform=X 走 SDK 免登。
 */
const SSO_UA_PATTERNS: Record<string, RegExp> = {
  wecom: /wxwork/i,
  dingtalk: /DingTalk/i,
  feishu: /Lark/i
}

const detectSsoPlatform = (): string | null => {
  const ua = (typeof navigator !== 'undefined' && navigator.userAgent) || ''
  for (const [platform, pattern] of Object.entries(SSO_UA_PATTERNS)) {
    if (pattern.test(ua)) return platform
  }
  return null
}

const silentEntryUrl = (platform: string, redirect: string): string => {
  const query = new URLSearchParams({ platform, redirect })
  return `${window.location.origin}${window.location.pathname}?v=${ENTRY_VERSION}#/silent?${query.toString()}`
}

router.beforeEach(async (to, _from, next) => {
  document.title = (to.meta.title as string) || '神秘访客管理系统'
  if (to.meta.noAuth) {
    next()
    return
  }
  const authStore = useAuthStore()
  if (!authStore.token) {
    // 在 SSO 容器里且不是免登页本身 → 优先走 SDK 免登；失败时 SilentLogin 自身会兜底回 /login
    const ssoPlatform = detectSsoPlatform()
    if (ssoPlatform && to.name !== 'SilentLogin') {
      window.location.replace(silentEntryUrl(ssoPlatform, to.fullPath))
      return
    }
    next({ name: 'Login', query: { redirect: to.fullPath } })
    return
  }
  if (!authStore.userInfo) {
    try {
      await authStore.fetchUserInfo()
    } catch {
      authStore.logout()
      next({ name: 'Login', query: { redirect: to.fullPath } })
      return
    }
  }
  next()
})

export default router
