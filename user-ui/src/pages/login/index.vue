<template>
  <div class="login-page">
    <!-- 左侧品牌区（桌面可见） -->
    <aside class="brand-pane">
      <div class="brand-inner">
        <h1 class="brand-title">神秘访客管理系统</h1>
        <p class="brand-tagline">登录账号继续使用神秘访客管理系统</p>
      </div>
      <div class="brand-footer">© {{ year }} {{ brandName }}. All rights reserved.</div>
    </aside>

    <!-- 右侧登录表单 -->
    <main class="form-pane">
      <div class="form-wrapper">
        <!-- 租户缺失错误态 -->
        <div v-if="tenantError" class="error-card">
          <h2>无法识别租户</h2>
          <p v-if="tenantError === 'NO_CODE'">
            请通过租户域名访问，例如：<code>&lt;租户编码&gt;.{{ baseDomain }}</code>
          </p>
          <p v-else-if="tenantError === 'NOT_FOUND'">
            租户 <code>{{ tenantStore.code }}</code> 不存在或已停用，请联系管理员。
          </p>
          <p v-else>网络异常，请稍后重试。</p>
        </div>

        <!-- 登录表单 -->
        <div v-else class="form-card">
          <div class="card-brand-mark">
            <div class="brand-logo form-brand-logo">
              <img v-if="brand?.logoUrl" :src="brand.logoUrl" alt="logo" />
              <span v-else>{{ logoInitials }}</span>
            </div>
          </div>

          <van-form @submit="handleLogin" class="login-form">
            <van-cell-group inset>
              <van-field
                v-model="form.username"
                name="username"
                label="账号"
                placeholder="请输入账号"
                :rules="[{ required: true, message: '请输入账号' }]"
              />
              <van-field
                v-model="form.password"
                type="password"
                name="password"
                label="密码"
                placeholder="请输入密码"
                :rules="[{ required: true, message: '请输入密码' }]"
              />
              <van-field
                v-if="captchaEnabled"
                v-model="form.code"
                name="code"
                label="验证码"
                placeholder="请输入验证码"
                :rules="[{ required: true, message: '请输入验证码' }]"
              >
                <template #button>
                  <img
                    v-if="codeUrl"
                    :src="codeUrl"
                    class="captcha-img"
                    alt="captcha"
                    @click="loadCode"
                  />
                  <button v-else class="captcha-retry" type="button" @click="loadCode">
                    刷新
                  </button>
                </template>
              </van-field>
            </van-cell-group>
            <div class="login-btn">
              <van-button round block type="primary" native-type="submit" :loading="loading">
                登 录
              </van-button>
            </div>
          </van-form>
        </div>
      </div>
    </main>

  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { showToast } from 'vant'
import { useAuthStore } from '@/stores/auth'
import { useTenantStore } from '@/stores/tenant'
import { getCodeImg } from '@/api/auth'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()
const tenantStore = useTenantStore()
const loading = ref(false)
const year = new Date().getFullYear()

const form = reactive({
  username: '',
  password: '',
  code: '',
  uuid: ''
})

const captchaEnabled = ref(true)
const codeUrl = ref('')

const brand = computed(() => tenantStore.brand)
const brandName = computed(() => brand.value?.brandName || '神秘访客管理系统')
const logoInitials = computed(() => (brandName.value || 'S1').slice(0, 2).toUpperCase())
const tenantError = computed(() => tenantStore.error)
const baseDomain = computed(() => {
  const host = (typeof window !== 'undefined' && window.location.hostname) || ''
  const parts = host.split('.')
  return parts.length >= 3 ? parts.slice(1).join('.') : 'your-domain.com'
})

async function loadCode() {
  try {
    const { data } = await getCodeImg()
    captchaEnabled.value = data?.captchaEnabled !== false
    if (captchaEnabled.value) {
      codeUrl.value = 'data:image/png;base64,' + data.img
      form.uuid = data.uuid
    }
  } catch {
    captchaEnabled.value = true
    codeUrl.value = ''
    showToast('验证码加载失败，请重试')
  }
}

async function handleLogin() {
  if (!tenantStore.code) {
    showToast('租户上下文缺失')
    return
  }
  loading.value = true
  try {
    await authStore.login({
      username: form.username,
      password: form.password,
      tenantCode: tenantStore.code,
      code: captchaEnabled.value ? form.code : undefined,
      uuid: captchaEnabled.value ? form.uuid : undefined
    })
    try {
      await authStore.fetchUserInfo()
    } catch { /* ignore */ }
    const redirect = (route.query.redirect as string) || '/'
    router.replace(redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/')
  } catch (e: any) {
    showToast(e.message || '登录失败')
    if (captchaEnabled.value) loadCode()
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await tenantStore.loadBrand()
  if (!tenantStore.error) loadCode()
})
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  min-height: 100dvh;
  display: grid;
  grid-template-columns: 1fr;
  background: var(--surface);
}

/* 品牌面板：桌面可见 */
.brand-pane {
  display: none;
  padding: 48px 56px;
  background: linear-gradient(155deg, var(--color-primary-container) 0%, var(--color-primary) 100%);
  color: var(--color-on-primary);
  flex-direction: column;
  justify-content: space-between;
  position: relative;
  overflow: hidden;
}
.brand-pane::before {
  content: '';
  position: absolute;
  inset: -40% -10% auto auto;
  width: 520px;
  height: 520px;
  background: radial-gradient(circle, rgba(255, 255, 255, 0.18), transparent 70%);
  pointer-events: none;
}
.brand-inner {
  position: relative;
}
.brand-logo {
  width: auto;
  min-width: 56px;
  min-height: 56px;
  max-width: 100%;
  max-height: 72px;
  border-radius: var(--radius-md);
  background: rgba(255, 255, 255, 0.15);
  backdrop-filter: blur(10px);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: var(--fs-h2);
  font-weight: 700;
  margin-bottom: 32px;
  overflow: hidden;
}
.brand-logo img {
  width: auto;
  height: auto;
  max-width: 100%;
  max-height: 72px;
  object-fit: contain;
  display: block;
}
.brand-logo.sm {
  width: auto;
  min-width: 48px;
  min-height: 48px;
  max-width: 100%;
  max-height: 48px;
  font-size: var(--fs-lead);
  margin: 0 auto 16px;
  background: var(--color-primary);
  color: var(--color-on-primary);
  backdrop-filter: none;
}
.brand-logo.sm img {
  max-height: 48px;
}
.brand-title {
  font-size: var(--fs-display);
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.02em;
  margin: 0;
}
.brand-tagline {
  font-size: var(--fs-lead);
  margin: 12px 0 48px;
  opacity: 0.9;
}
.brand-features {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.brand-features li {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: var(--fs-sub);
  opacity: 0.95;
}
.brand-features .bullet {
  font-size: var(--fs-caption);
  opacity: 0.7;
}
.brand-footer {
  font-size: var(--fs-meta);
  opacity: 0.7;
}

/* 表单面板 */
.form-pane {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px 20px;
}
.form-wrapper {
  width: 100%;
  max-width: 440px;
}
.form-card {
  background: var(--surface-container-lowest);
  border-radius: var(--radius-xl);
  padding: 32px 24px;
  box-shadow: var(--elev-2);
}
.card-brand-mark {
  display: flex;
  justify-content: center;
  margin-bottom: 24px;
}
.form-brand-logo {
  margin-bottom: 0;
  background: transparent;
  backdrop-filter: none;
  box-shadow: none;
  max-height: 96px;
}
.form-brand-logo img {
  max-height: 96px;
}
.login-form :deep(.van-cell-group--inset) {
  margin: 0;
  border-radius: var(--radius-md);
  overflow: hidden;
  background: var(--surface-container-low);
}
.login-form :deep(.van-field) {
  background: transparent;
}

.error-card {
  background: var(--surface-container-lowest);
  border-radius: var(--radius-xl);
  padding: 32px 24px;
  box-shadow: var(--elev-2);
  text-align: center;
}
.error-card h2 {
  font-size: var(--fs-h2);
  font-weight: 700;
  color: var(--text-primary);
  margin: 0 0 12px;
}
.error-card p {
  font-size: var(--fs-small);
  color: var(--text-muted);
  line-height: 1.6;
  overflow-wrap: anywhere;
  margin: 0;
}
.error-card code {
  background: var(--surface-container-low);
  padding: 2px 6px;
  border-radius: 4px;
  font-family: var(--font-mono, monospace);
  color: var(--color-primary);
}

.login-btn {
  margin-top: 20px;
}
.login-btn :deep(.van-button) {
  height: 48px;
  font-size: var(--fs-sub);
  font-weight: 600;
  background: var(--color-primary);
  border-color: var(--color-primary);
}
.captcha-retry {
  min-width: var(--touch-min);
  min-height: var(--touch-min);
  border: 0;
  background: transparent;
  color: var(--color-primary);
  font-size: var(--fs-small);
}
.captcha-img {
  height: var(--touch-min);
  width: auto;
  object-fit: contain;
  cursor: pointer;
  border-radius: var(--radius-sm);
}

/* 桌面分屏 */
@media (min-width: 1024px) {
  .login-page {
    grid-template-columns: 1.05fr 0.95fr;
  }
  .brand-pane {
    display: flex;
  }
  .form-card, .error-card {
    padding: 40px 36px;
  }
  .card-brand-mark {
    margin-bottom: 28px;
  }
}
</style>
