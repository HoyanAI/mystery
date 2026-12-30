<template>
  <div class="login-page">
    <!-- 左侧品牌区（桌面可见） -->
    <aside class="brand-pane">
      <div class="brand-inner">
        <div class="brand-logo">神</div>
        <h1 class="brand-title">神秘访客管理系统</h1>
        <p class="brand-tagline">{{ t('login.tagline') }}</p>
      </div>
      <div class="brand-footer">© {{ year }} 神秘访客管理系统. All rights reserved.</div>
    </aside>

    <!-- 右侧登录表单 -->
    <main class="form-pane">
      <div class="form-wrapper">
        <!-- 移动端品牌头 -->
        <div class="mobile-brand">
          <div class="brand-logo sm">神</div>
          <h1>神秘访客管理系统</h1>
          <p>{{ t('login.tagline') }}</p>
        </div>

        <div class="form-card">
          <div v-if="showLoginLanguageSwitch" class="login-language"><LangSelect /></div>
          <header class="form-header">
            <h2>{{ t('login.welcome') }}</h2>
            <p>{{ t('login.subtitle') }}</p>
          </header>

          <el-form ref="loginRef" :model="loginForm" :rules="loginRules" label-position="top">
            <el-form-item :label="t('login.tenant')" v-if="tenantEnabled" prop="tenantId">
              <el-select v-model="loginForm.tenantId" filterable :placeholder="t('login.selectPlaceholder')" style="width: 100%">
                <el-option v-for="item in tenantList" :key="item.tenantId" :label="item.companyName" :value="item.tenantId"></el-option>
              </el-select>
            </el-form-item>

            <el-form-item :label="t('login.username')" prop="username">
              <el-input v-model="loginForm.username" :placeholder="t('login.rule.username.required')" size="large" />
            </el-form-item>

            <el-form-item :label="t('login.password')" prop="password">
              <el-input v-model="loginForm.password" type="password" :placeholder="t('login.rule.password.required')" size="large" show-password @keyup.enter="handleLogin" />
            </el-form-item>

            <el-form-item v-if="captchaEnabled" :label="t('login.code')" prop="code">
              <div class="captcha-row">
                <el-input v-model="loginForm.code" :placeholder="t('login.rule.code.required')" size="large" class="captcha-input" />
                <img v-if="codeUrl" :src="codeUrl" class="code-img" @click="getCode" alt="captcha" />
                <el-button v-else class="code-retry" @click="getCode">{{ t('login.refresh') }}</el-button>
              </div>
            </el-form-item>

            <el-form-item class="remember-row">
              <el-checkbox v-model="loginForm.rememberMe">{{ t('login.rememberPassword') }}</el-checkbox>
            </el-form-item>

            <el-form-item class="submit-row">
              <el-button type="primary" size="large" style="width: 100%" :loading="loading" @click="handleLogin">
                {{ loading ? t('login.logging') : t('login.login') }}
              </el-button>
            </el-form-item>
          </el-form>
        </div>
      </div>
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import LangSelect from '@/components/LangSelect/index.vue';
import { showLoginLanguageSwitch } from '@/settings';
import { getCodeImg, getTenantList } from '@/api/login';
import { useUserStore } from '@/store/modules/user';
import { LoginData, TenantVO } from '@/api/types';
import { resolveTenantCode } from '@/utils/tenant';
import { to } from 'await-to-js';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const { t } = useI18n();

const title = import.meta.env.VITE_APP_TITLE;
const userStore = useUserStore();
const router = useRouter();

const year = new Date().getFullYear();

const loginForm = ref<LoginData>({
  tenantId: '000000',
  username: '',
  password: '',
  rememberMe: false,
  code: '',
  uuid: ''
} as LoginData);

const loginRules = computed(() => ({
  tenantId: [{ required: true, message: t('login.rule.tenantId.required'), trigger: 'change' }],
  username: [{ required: true, message: t('login.rule.username.required'), trigger: 'blur' }],
  password: [{ required: true, message: t('login.rule.password.required'), trigger: 'blur' }],
  code: [{ required: true, message: t('login.rule.code.required'), trigger: 'blur' }]
}));

const codeUrl = ref('');
const loading = ref(false);
const captchaEnabled = ref(true);
const tenantEnabled = ref(true);
const loginRef = ref();
const tenantList = ref<TenantVO[]>([]);

const handleLogin = async () => {
  const valid = await loginRef.value?.validate().catch(() => false);
  if (!valid) return;

  loading.value = true;

  if (loginForm.value.rememberMe) {
    localStorage.setItem('username', loginForm.value.username);
    localStorage.setItem('password', loginForm.value.password);
  }

  const [err] = await to(userStore.login(loginForm.value));
  loading.value = false;

  if (!err) {
    await router.push('/');
  } else if (captchaEnabled.value) {
    getCode();
  }
};

const getCode = async () => {
  const res = await getCodeImg();
  const { data } = res;
  captchaEnabled.value = data.captchaEnabled !== false;
  if (captchaEnabled.value) {
    codeUrl.value = 'data:image/png;base64,' + data.img;
    loginForm.value.uuid = data.uuid;
  }
};

const initTenantList = async () => {
  const { data } = await getTenantList(false);
  tenantEnabled.value = data.tenantEnabled !== false;
  if (tenantEnabled.value) {
    tenantList.value = data.voList || [];
    if (tenantList.value.length > 0) {
      loginForm.value.tenantId = tenantList.value[0].tenantId;
    }
  }
};

onMounted(() => {
  getCode();
  // /auth/tenant/list 后端限定 X-Tenant-Code=root，非 root 子域名是单租户登录页，不需要下拉
  if (resolveTenantCode() === 'root') initTenantList();

  // 记住密码
  const username = localStorage.getItem('username');
  const password = localStorage.getItem('password');
  if (username) loginForm.value.username = username;
  if (password) loginForm.value.password = password;
});
</script>

<style lang="scss" scoped>
.login-language { display: flex; justify-content: flex-end; margin-bottom: 12px; }
.login-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1fr;
  background: var(--surface, #f5f7fb);
  font-family: var(--font-sans);
}

/* 品牌面板：桌面可见 */
.brand-pane {
  display: none;
  padding: 48px 56px;
  background: linear-gradient(155deg, var(--color-brand-deep) 0%, var(--color-brand-primary) 55%, var(--color-brand-accent) 100%);
  color: #fff;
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
.brand-pane::after {
  content: '';
  position: absolute;
  inset: auto auto -30% -20%;
  width: 460px;
  height: 460px;
  background: radial-gradient(circle, color-mix(in srgb, var(--color-brand-accent) 35%, transparent), transparent 70%);
  pointer-events: none;
}
.brand-inner {
  position: relative;
}
.brand-logo {
  width: 56px;
  height: 56px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.15);
  backdrop-filter: blur(10px);
  display: grid;
  place-items: center;
  font-size: 22px;
  font-weight: 700;
  margin-bottom: 32px;
  color: #fff;
}
.brand-logo.sm {
  width: 48px;
  height: 48px;
  font-size: 18px;
  margin: 0 auto 16px;
  background: linear-gradient(155deg, var(--color-brand-deep), var(--color-brand-accent));
  color: #fff;
  backdrop-filter: none;
}
.brand-title {
  font-size: 44px;
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.02em;
  margin: 0;
  color: #fff;
}
.brand-tagline {
  font-size: 17px;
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
  font-size: 15px;
  opacity: 0.95;
}
.brand-features .bullet {
  font-size: 10px;
  opacity: 0.7;
}
.brand-footer {
  position: relative;
  font-size: 13px;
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
.mobile-brand {
  text-align: center;
  margin-bottom: 24px;
}
.mobile-brand h1 {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary, #1a1c1e);
  margin: 0;
}
.mobile-brand p {
  font-size: 14px;
  color: var(--text-muted, #707784);
  margin-top: 4px;
}
.form-card {
  background: var(--surface-container-lowest, #fff);
  border-radius: var(--radius-xl, 24px);
  padding: 24px;
  box-shadow: var(--elev-2, 0 2px 6px rgba(10, 14, 24, 0.06), 0 4px 12px rgba(10, 14, 24, 0.08));
}
.form-header {
  margin-bottom: 20px;
}
.form-header h2 {
  font-size: 26px;
  font-weight: 700;
  color: var(--text-primary, #1a1c1e);
  margin: 0;
  letter-spacing: -0.01em;
}
.form-header p {
  font-size: 14px;
  color: var(--text-muted, #707784);
  margin-top: 6px;
  margin-bottom: 0;
}

.captcha-row {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
}
.captcha-input {
  flex: 1;
}
.code-img {
  width: 120px;
  height: 40px;
  cursor: pointer;
  border-radius: var(--radius-md, 8px);
  vertical-align: middle;
  flex-shrink: 0;
}

.remember-row {
  margin-bottom: 12px;
}
.submit-row {
  margin-bottom: 0;
}

:deep(.el-form-item__label) {
  font-weight: 500;
  color: var(--text-primary, #1a1c1e);
}

/* 桌面分屏 */
@media (min-width: 1024px) {
  .login-page {
    grid-template-columns: 1.05fr 0.95fr;
  }
  .brand-pane {
    display: flex;
  }
  .mobile-brand {
    display: none;
  }
  .form-card {
    padding: 40px;
  }
}
</style>
