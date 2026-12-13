<template>
  <div class="login-page">
    <main class="form-pane">
      <div class="form-wrapper">
        <div class="form-card">
          <h1 class="title">神秘访客</h1>
          <p class="subtitle">访问员登录</p>

          <van-tabs v-model:active="tab" shrink class="login-tabs">
            <van-tab title="密码登录" name="password" />
            <van-tab title="短信登录" name="sms" />
          </van-tabs>

          <van-form class="login-form" @submit="handleLogin">
            <van-cell-group inset>
              <van-field
                v-model="form.mobile"
                type="tel"
                name="mobile"
                label="手机号"
                maxlength="11"
                placeholder="请输入手机号"
                :rules="mobileRules"
              />
              <van-field
                v-if="tab === 'password'"
                v-model="form.password"
                type="password"
                name="password"
                label="密码"
                placeholder="请输入密码"
                :rules="[{ required: true, message: '请输入密码' }]"
              />
              <van-field
                v-else
                v-model="form.smsCode"
                type="digit"
                name="smsCode"
                label="验证码"
                maxlength="6"
                placeholder="请输入验证码"
                :rules="[{ required: true, message: '请输入验证码' }]"
              >
                <template #button>
                  <button class="sms-btn" type="button" :disabled="sms.disabled.value" @click="sms.send(form.mobile)">
                    {{ sms.text.value }}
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

          <p class="footer-link">
            没有账号？<router-link to="/register">去注册</router-link>
          </p>
        </div>
      </div>
    </main>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { showToast } from 'vant'
import { useAuthStore } from '@/stores/auth'
import { useSmsCode } from '@/composables/useSmsCode'
import { isMobile } from '@/utils/validate'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()
const loading = ref(false)
const tab = ref<'password' | 'sms'>('password')
const sms = useSmsCode('login')

const form = reactive({
  mobile: '',
  password: '',
  smsCode: ''
})

const mobileRules = [
  { required: true, message: '请输入手机号' },
  { validator: (v: string) => isMobile(v), message: '手机号格式不正确' }
]

async function handleLogin() {
  loading.value = true
  try {
    if (tab.value === 'password') {
      await authStore.loginByPassword(form.mobile, form.password)
    } else {
      await authStore.loginBySms(form.mobile, form.smsCode)
    }
    try {
      await authStore.fetchUserInfo()
    } catch { /* 守卫会再取一次 */ }
    const redirect = (route.query.redirect as string) || '/'
    router.replace(redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/')
  } catch (e: any) {
    showToast(e.message || '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  min-height: 100dvh;
  background: var(--surface);
}
.form-pane {
  min-height: 100vh;
  min-height: 100dvh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-6) var(--space-4);
}
.form-wrapper {
  width: 100%;
  max-width: 440px;
}
.form-card {
  background: var(--surface-container-lowest);
  border-radius: var(--radius-xl);
  padding: var(--space-6) var(--space-5);
  box-shadow: var(--elev-2);
}
.title {
  font-size: var(--fs-h1);
  font-weight: 700;
  color: var(--text-primary);
  text-align: center;
  margin: 0;
}
.subtitle {
  font-size: var(--fs-small);
  color: var(--text-muted);
  text-align: center;
  margin: var(--space-2) 0 var(--space-4);
}
.login-tabs {
  margin-bottom: var(--space-4);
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
.login-btn {
  margin-top: var(--space-5);
}
.login-btn :deep(.van-button) {
  height: 48px;
  font-size: var(--fs-sub);
  font-weight: 600;
  background: var(--color-primary);
  border-color: var(--color-primary);
}
.sms-btn {
  min-height: var(--touch-min);
  border: 0;
  background: transparent;
  color: var(--color-primary);
  font-size: var(--fs-small);
}
.sms-btn:disabled {
  color: var(--text-muted);
}
.footer-link {
  margin: var(--space-4) 0 0;
  text-align: center;
  font-size: var(--fs-small);
  color: var(--text-muted);
}
.footer-link a {
  color: var(--color-primary);
}
</style>
