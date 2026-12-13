import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { Lazyload, Locale } from 'vant'
import zhCN from 'vant/es/locale/lang/zh-CN'
import 'vant/lib/index.css'
import './styles/tokens.css'
import App from './App.vue'
import router from './router'
import { ssoSilentLogin } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'

Locale.use('zh-CN', zhCN)

const ENTRY_VERSION = '20260618'

function ensureEntryVersionForSilentRoute() {
  const sp = new URLSearchParams(window.location.search)
  if (sp.toString() || !window.location.hash.startsWith('#/silent')) {
    return false
  }
  window.location.replace(
    `${window.location.origin}${window.location.pathname}?v=${ENTRY_VERSION}${window.location.hash}`
  )
  return true
}

/**
 * 企微 H5 OAuth2 回跳处理：企微把 code/state 拼在 origin 根路径的真实 query 上
 * （hash 模式下 route.query 读不到），需在挂载前读 location.search 完成换令牌，
 * 再把 URL 收敛到目标 hash 路由、清掉 query（避免 code 残留）。
 */
async function handleWecomOAuthReturn() {
  const sp = new URLSearchParams(window.location.search)
  if (sp.get('sso') !== 'wecom' || !sp.get('code')) {
    return
  }
  const code = sp.get('code') as string
  const state = sp.get('state') || undefined
  const to = sp.get('to') || '/'
  const target = to.startsWith('/') ? to : '/' + to
  const authStore = useAuthStore()
  try {
    const res: any = await ssoSilentLogin({ platform: 'wecom', code, state })
    const data = res?.data ?? res
    const token =
      data?.access_token ?? data?.accessToken ?? data?.token ?? data?.data?.access_token
    if (!token) throw new Error('未获取到登录令牌')
    authStore.setToken(token)
    window.history.replaceState(null, '', `${window.location.pathname}#${target}`)
  } catch (e: any) {
    const msg = e?.response?.data?.msg ?? e?.message ?? '企微免登失败'
    window.history.replaceState(
      null,
      '',
      `${window.location.pathname}#/login?err=${encodeURIComponent(msg)}`
    )
  }
}

async function bootstrap() {
  if (ensureEntryVersionForSilentRoute()) return
  const app = createApp(App)
  // 先激活 pinia，request 拦截器 / authStore 依赖它
  app.use(createPinia())
  // 挂载前处理企微 OAuth 回跳，使 router 初始导航时已是正确的 hash + token
  await handleWecomOAuthReturn()
  app.use(router)
  app.use(Lazyload)
  // 初始守卫及登录页加载完成后再挂载，避免短暂显示登录后的外层布局。
  await router.isReady()
  app.mount('#app')
}

bootstrap()
