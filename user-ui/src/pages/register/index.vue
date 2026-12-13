<template>
  <div class="register-page">
    <main class="form-pane">
      <div class="form-wrapper">
        <div class="form-card">
          <h1 class="title">访问员注册</h1>
          <p class="subtitle">注册后即可登录神秘访客</p>

          <van-form class="register-form" @submit="handleRegister">
            <van-cell-group inset>
              <van-field
                v-model="form.mobile"
                type="tel"
                name="mobile"
                label="手机号"
                maxlength="11"
                placeholder="请输入手机号"
                :rules="[
                  { required: true, message: '请输入手机号' },
                  { validator: isMobile, message: '手机号格式不正确' }
                ]"
              />
              <van-field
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
              <van-field
                v-model="form.password"
                type="password"
                name="password"
                label="密码"
                maxlength="20"
                placeholder="6 到 20 位"
                :rules="[
                  { required: true, message: '请输入密码' },
                  { validator: isPassword, message: '密码需 6 到 20 位' }
                ]"
              />
              <van-field
                v-model="form.confirm"
                type="password"
                name="confirm"
                label="确认密码"
                maxlength="20"
                placeholder="再次输入密码"
                :rules="[
                  { required: true, message: '请再次输入密码' },
                  { validator: (v: string) => v === form.password, message: '两次密码不一致' }
                ]"
              />
              <van-field
                v-model="form.email"
                type="text"
                name="email"
                label="邮箱"
                placeholder="用于接收任务通知"
                :rules="[
                  { required: true, message: '请输入邮箱' },
                  { validator: isEmail, message: '邮箱格式不正确' }
                ]"
              />
              <van-field
                v-model="form.nickName"
                name="nickName"
                label="昵称"
                maxlength="30"
                placeholder="选填"
              />
            </van-cell-group>
            <div class="submit-btn">
              <van-button round block type="primary" native-type="submit" :loading="loading">
                注 册
              </van-button>
            </div>
          </van-form>

          <p class="footer-link">
            已有账号？<router-link to="/login">去登录</router-link>
          </p>
        </div>
      </div>
    </main>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { register } from '@/api/auth'
import { useSmsCode } from '@/composables/useSmsCode'
import { isMobile, isEmail, isPassword } from '@/utils/validate'

const router = useRouter()
const loading = ref(false)
const sms = useSmsCode('register')

const form = reactive({
  mobile: '',
  smsCode: '',
  password: '',
  confirm: '',
  email: '',
  nickName: ''
})

async function handleRegister() {
  loading.value = true
  try {
    await register({
      mobile: form.mobile,
      smsCode: form.smsCode,
      password: form.password,
      email: form.email,
      nickName: form.nickName.trim() || undefined
    })
    showToast('注册成功，请登录')
    router.replace('/login')
  } catch (e: any) {
    showToast(e.message || '注册失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.register-page {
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
  font-size: var(--fs-h2);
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
.register-form :deep(.van-cell-group--inset) {
  margin: 0;
  border-radius: var(--radius-md);
  overflow: hidden;
  background: var(--surface-container-low);
}
.register-form :deep(.van-field) {
  background: transparent;
}
.submit-btn {
  margin-top: var(--space-5);
}
.submit-btn :deep(.van-button) {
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
