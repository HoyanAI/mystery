<template>
  <div class="silent-shell">
    <div v-if="!errorReport" class="inner">
      <div class="spinner"></div>
      <p>{{ statusText }}</p>
    </div>

    <!-- 失败时常驻展示诊断报告，便于在企微 App 内直接收集 -->
    <div v-else class="error-card">
      <p class="error-title">免密登录失败</p>
      <pre class="error-report">{{ errorReport }}</pre>
      <div class="error-actions">
        <button class="btn" @click="copyReport">复制报错</button>
        <button class="btn" @click="retry">重试</button>
        <button class="btn primary" @click="goLogin">账号登录</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { ssoSilentLogin, ssoJsapiConfig, ssoAuthorizeUrl } from '@/api/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const statusText = ref('正在静默登录…')
/** 失败诊断报告：非空即在页面常驻展示，并已弹窗提示 */
const errorReport = ref('')

/** 各平台 H5 SDK CDN（与 web/ 端保持一致） */
const SDK_URLS: Record<string, string> = {
  dingtalk: 'https://g.alicdn.com/dingding/dingtalk-jsapi/2.15.0/dingtalk.open.js',
  wecom: 'https://res.wx.qq.com/open/js/jweixin-1.2.0.js',
  feishu: 'https://lf1-cdn-tos.bytegoofy.com/goofy/lark/op/h5-js-sdk-1.5.9.js'
}

function loadSdk(url: string): Promise<void> {
  return new Promise((resolve, reject) => {
    if ([...document.scripts].some(s => s.src === url)) {
      resolve()
      return
    }
    const s = document.createElement('script')
    s.src = url
    s.async = true
    s.onload = () => resolve()
    s.onerror = () => reject(new Error('SDK 加载失败: ' + url))
    document.head.appendChild(s)
  })
}

/** wx.config / h5sdk.config 签名所需的当前 URL（去 fragment） */
function currentUrlForSign(): string {
  const u = window.location.href
  const i = u.indexOf('#')
  return i >= 0 ? u.substring(0, i) : u
}

/**
 * 各平台拿 code：
 * - 钉钉：dd.runtime.permission.requestAuthCode（无需后端签名）
 * - 飞书：h5sdk.config 后 tt.requestAccess
 * 企微不在此处：改用 OAuth2 网页授权重定向，见 redirectWecomOAuth()。
 */
async function fetchAuthCode(platform: string): Promise<string> {
  const w = window as any
  switch (platform) {
    case 'dingtalk': {
      return await new Promise<string>((resolve, reject) => {
        if (!w.dd?.runtime?.permission?.requestAuthCode) {
          reject(new Error('dingtalk SDK 不可用'))
          return
        }
        w.dd.runtime.permission.requestAuthCode({
          corpId: (route.query.corpId as string) || '',
          onSuccess: (r: any) => resolve(r?.code ?? ''),
          onFail: (e: any) => reject(new Error(e?.errorMessage ?? 'dingtalk auth failed'))
        })
      })
    }
    case 'feishu': {
      const cfgRes: any = await ssoJsapiConfig({ platform: 'feishu', url: currentUrlForSign() })
      const cfg = cfgRes?.data ?? cfgRes
      const h5sdk = w.h5sdk
      if (!h5sdk?.ready || !h5sdk?.config) {
        throw new Error('feishu SDK 不可用')
      }
      await new Promise<void>((resolve, reject) => {
        h5sdk.config({
          appId: cfg.appId,
          timestamp: cfg.timestamp,
          nonceStr: cfg.nonceStr,
          signature: cfg.signature,
          jsApiList: ['requestAccess']
        })
        h5sdk.ready(() => resolve())
        h5sdk.error?.((err: any) => reject(new Error(err?.errMsg ?? 'h5sdk.config failed')))
      })
      return await new Promise<string>((resolve, reject) => {
        w.tt?.requestAccess?.({
          appID: cfg.appId,
          scopeList: [],
          success: (r: any) => resolve(r?.code ?? ''),
          fail: (e: any) => reject(new Error(e?.errMsg ?? 'feishu requestAccess failed'))
        })
      })
    }
    default:
      throw new Error('不支持的平台: ' + platform)
  }
}

/** 组装诊断报告：失败步骤 + 精确错误 + 运行环境，方便弹窗收集 */
function buildReport(step: string, msg: string, platform: string): string {
  const ua = navigator.userAgent
  const inWework = /wxwork/i.test(ua)
  return [
    `步骤：${step}`,
    `错误：${msg}`,
    `平台：${platform}`,
    `协议：${window.location.protocol}${window.location.protocol === 'http:' ? '（企微JSSDK要求HTTPS）' : ''}`,
    `签名URL：${currentUrlForSign()}`,
    `页面URL：${window.location.href}`,
    `企微容器：${inWework ? '是' : '否（疑似不在企业微信App内打开）'}`,
    `时间：${new Date().toLocaleString()}`,
    `UA：${ua}`
  ].join('\n')
}

/** 失败统一出口：弹窗 + 页面常驻，不再静默跳走 */
function fail(step: string, msg: string, platform: string) {
  const report = buildReport(step, msg, platform)
  errorReport.value = report
  // 企微 webview 打不开控制台，用原生弹窗兜底收集
  try {
    window.alert(report)
  } catch {
    /* ignore */
  }
  // 仍保留控制台输出，便于有调试条件时排查
  console.error('[SilentLogin]', report)
}

async function copyReport() {
  try {
    await navigator.clipboard.writeText(errorReport.value)
    window.alert('已复制')
  } catch {
    // http / webview 下 clipboard 不可用时，退化为选中文本
    const ta = document.createElement('textarea')
    ta.value = errorReport.value
    document.body.appendChild(ta)
    ta.select()
    try {
      document.execCommand('copy')
      window.alert('已复制')
    } catch {
      window.alert('复制失败，请手动长按选择文本')
    }
    document.body.removeChild(ta)
  }
}

function retry() {
  window.location.reload()
}

function goLogin() {
  router.replace({ name: 'Login' })
}

function extractAuthorizeUrl(res: any): string {
  const candidates = [res, res?.data, res?.data?.data, res?.msg, res?.data?.msg]
  return candidates.find((value) => typeof value === 'string' && /^https?:\/\//.test(value)) || ''
}

/**
 * 企微改用 OAuth2 网页授权重定向（snsapi_base 静默）取 code：
 * 服务端拼 authorize URL → 整页跳转 → 企微回跳到 origin 根路径(带 code/state) →
 * 由 main.ts 启动拦截处理。此函数只负责"跳出去"，正常情况下页面会离开、不返回。
 */
async function redirectWecomOAuth() {
  try {
    statusText.value = '正在跳转企业微信授权…'
    const to = (route.query.redirect as string) || '/'
    // 回跳落地用 origin 根路径 + 标记：code/state 在 # 之前的真实 query，hash 模式下需启动时读 location.search
    const landing = `${window.location.origin}/?sso=wecom&to=${encodeURIComponent(to)}`
    const res: any = await ssoAuthorizeUrl({ platform: 'wecom', redirect: landing })
    const url = extractAuthorizeUrl(res)
    if (!url || typeof url !== 'string') throw new Error('未获取到授权链接')
    window.location.replace(url)
  } catch (e: any) {
    const msg = e?.response?.data?.msg ?? e?.message ?? '跳转企微授权失败'
    fail('企微网页授权跳转', msg, 'wecom')
  }
}

onMounted(async () => {
  const platform = (route.query.platform as string) || ''
  if (!platform || !SDK_URLS[platform]) {
    fail('参数校验', 'invalid platform: ' + platform, platform)
    return
  }

  // 企微：OAuth2 重定向（不再走 wx.config/agentConfig/getAuthCode）
  if (platform === 'wecom') {
    await redirectWecomOAuth()
    return
  }

  let step = '加载平台 SDK'
  try {
    statusText.value = '加载平台 SDK…'
    await loadSdk(SDK_URLS[platform])

    step = '获取授权码（JSSDK）'
    statusText.value = '获取授权码…'
    const code = await fetchAuthCode(platform)
    if (!code) throw new Error('未获取到授权码')

    step = '换取登录凭证（silent-login）'
    statusText.value = '换取登录凭证…'
    const res: any = await ssoSilentLogin({ platform, code })
    const data = res?.data ?? res
    const token =
      data?.access_token ?? data?.accessToken ?? data?.token ?? data?.data?.access_token
    if (!token) throw new Error('未获取到登录令牌')

    authStore.setToken(token)
    try {
      await authStore.fetchUserInfo()
    } catch {
      /* ignore — 守卫会兜底 */
    }
    const target = (route.query.redirect as string) || '/'
    router.replace(target)
  } catch (e: any) {
    const msg = e?.response?.data?.msg ?? e?.message ?? '静默登录失败'
    fail(step, msg, platform)
  }
})
</script>

<style scoped>
.silent-shell {
  min-height: 100vh;
  min-height: 100dvh;
  display: grid;
  place-items: center;
  background: var(--surface);
}
.inner {
  text-align: center;
  color: var(--text-muted);
  font-size: var(--fs-sub);
}
.spinner {
  width: 32px;
  height: 32px;
  margin: 0 auto;
  border: 3px solid var(--border-color);
  border-top-color: var(--color-primary);
  border-radius: 50%;
  animation: spin 1.2s linear infinite;
}
.inner p {
  margin-top: 12px;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
.error-card {
  width: min(92vw, 480px);
  background: var(--surface-container-lowest);
  border-radius: var(--radius-md);
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.08);
  padding: 20px;
}
.error-title {
  margin: 0 0 12px;
  font-size: var(--fs-body);
  font-weight: 600;
  color: var(--color-danger);
}
.error-report {
  margin: 0;
  padding: 12px;
  background: var(--surface-container-low);
  border-radius: var(--radius-sm);
  font-size: var(--fs-caption);
  line-height: 1.6;
  color: var(--text-primary);
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 50vh;
  overflow: auto;
  -webkit-user-select: text;
  user-select: text;
}
.error-actions {
  display: flex;
  gap: 10px;
  margin-top: 16px;
}
.btn {
  flex: 1;
  min-height: var(--touch-min);
  padding: 0;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-sm);
  background: var(--surface-container-lowest);
  color: var(--text-primary);
  font-size: var(--fs-small);
  cursor: pointer;
}
.btn.primary {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: var(--color-on-primary);
}
</style>
