<template>
  <div class="login-page">
    <!-- 左侧品牌区（桌面可见） -->
    <aside class="brand-pane">
      <div class="brand-inner">
        <h1 class="brand-title">神秘访客管理系统</h1>
        <p class="brand-tagline">{{ t('login.tagline') }}</p>
      </div>
      <div class="brand-footer">© {{ year }} {{ brandName }}. All rights reserved.</div>
    </aside>

    <!-- 右侧登录表单 -->
    <main class="form-pane">
      <div class="form-wrapper">
        <!-- 移动端品牌头 -->
        <div class="mobile-brand">
          <div class="brand-logo sm">
            <img v-if="brand?.logoUrl" :src="brand.logoUrl" alt="logo" />
            <span v-else>{{ logoInitials }}</span>
          </div>
          <h1>神秘访客管理系统</h1>
          <p>{{ t('login.tagline') }}</p>
        </div>

        <div class="form-card">
          <div v-if="showLoginLanguageSwitch" class="login-language"><LangSelect /></div>
          <div class="card-brand-mark desktop-only">
            <div class="brand-logo card subtle">
              <img v-if="brand?.logoUrl" :src="brand.logoUrl" alt="logo" />
              <span v-else>{{ logoInitials }}</span>
            </div>
          </div>

          <!-- 密码登录 -->
          <el-form
            v-if="showPassword"
            ref="loginRef"
            :model="loginForm"
            :rules="loginRules"
            label-position="top"
          >
            <el-form-item :label="t('login.username')" prop="username">
              <el-input v-model="loginForm.username" :placeholder="t('login.rule.username.required')" size="large" />
            </el-form-item>

            <el-form-item :label="t('login.password')" prop="password">
              <el-input
                v-model="loginForm.password"
                type="password"
                :placeholder="t('login.rule.password.required')"
                size="large"
                show-password
                @keyup.enter="handleLogin"
              />
            </el-form-item>

            <el-form-item v-if="captchaEnabled" :label="t('login.code')" prop="code">
              <div class="captcha-row">
                <el-input
                  v-model="loginForm.code"
                  :placeholder="t('login.rule.code.required')"
                  size="large"
                  class="captcha-input"
                />
                <img v-if="codeUrl" :src="codeUrl" class="code-img" @click="getCode" alt="captcha" />
                <el-button v-else class="code-retry" @click="getCode">{{ t('login.refresh') }}</el-button>
              </div>
            </el-form-item>

            <el-form-item class="remember-row">
              <el-checkbox v-model="loginForm.rememberMe">{{ t('login.rememberPassword') }}</el-checkbox>
            </el-form-item>

            <el-form-item class="submit-row">
              <el-button
                type="primary"
                size="large"
                style="width: 100%"
                :loading="loading"
                @click="handleLogin"
              >
                {{ loading ? t('login.logging') : t('login.login') }}
              </el-button>
            </el-form-item>
          </el-form>

          <!-- 分隔线：同时启用 password+sso 时 -->
          <div v-if="showPassword && showSso" class="divider">
            <span>{{ t('login.or') }}</span>
          </div>

          <!-- SSO 按钮 -->
          <SsoButtons
            v-if="showSso && (brand?.ssoPlatforms?.length ?? 0) > 0"
            :platforms="brand?.ssoPlatforms ?? []"
          />

          <!-- SSO_ONLY 但没有可用平台：空状态提示 -->
          <div
            v-if="brand?.loginMode === 'SSO_ONLY' && (brand?.ssoPlatforms?.length ?? 0) === 0"
            class="empty-state"
          >
            {{ t('login.openFromWorkbench') }}
          </div>
        </div>
      </div>
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { to } from 'await-to-js';
import { ElMessage } from 'element-plus';
import { getCodeImg } from '@/api/login';
import { useUserStore } from '@/store/modules/user';
import { useTenantStore } from '@/store/modules/tenant';
import type { LoginData } from '@/api/types';
import SsoButtons from '@/views/tenant/_shared/SsoButtons.vue';
import LangSelect from '@/components/LangSelect/index.vue';
import { showLoginLanguageSwitch } from '@/settings';
import { useI18n } from 'vue-i18n';

const { t } = useI18n();

const userStore = useUserStore();
const tenantStore = useTenantStore();
const router = useRouter();

const year = new Date().getFullYear();
const brand = computed(() => tenantStore.brand);
const brandName = computed(
  () => brand.value?.brandName || import.meta.env.VITE_APP_TITLE || '神秘访客管理系统'
);
const logoInitials = computed(() => {
  const n = brandName.value || 'S1';
  // 取前两位字符作为占位 logo
  return n.slice(0, 2).toUpperCase();
});

const showPassword = computed(() => {
  const m = brand.value?.loginMode ?? 'BOTH';
  return m === 'PASSWORD_ONLY' || m === 'BOTH';
});
const showSso = computed(() => {
  const m = brand.value?.loginMode ?? 'BOTH';
  return m === 'SSO_ONLY' || m === 'BOTH';
});

const loginForm = ref<LoginData>({
  // 兼容现有后端：同时传 tenantCode（新）和 tenantId（旧，可空）
  tenantId: '',
  username: '',
  password: '',
  rememberMe: false,
  code: '',
  uuid: '',
  clientId: import.meta.env.VITE_APP_CLIENT_ID as string,
  grantType: 'password'
} as LoginData & { tenantCode?: string });

const loginRules = computed(() => ({
  username: [{ required: true, message: t('login.rule.username.required'), trigger: 'blur' }],
  password: [{ required: true, message: t('login.rule.password.required'), trigger: 'blur' }],
  code: [{ required: true, message: t('login.rule.code.required'), trigger: 'blur' }]
}));

const codeUrl = ref('');
const loading = ref(false);
const captchaEnabled = ref(true);
const loginRef = ref();

const handleLogin = async () => {
  const valid = await loginRef.value?.validate().catch(() => false);
  if (!valid) return;

  loading.value = true;

  if (loginForm.value.rememberMe) {
    localStorage.setItem('username', loginForm.value.username ?? '');
    localStorage.setItem('password', loginForm.value.password ?? '');
  }

  // 注入 tenantCode（来自 tenantStore，支持后端 tenant-resolve 过滤器）
  const payload = {
    ...loginForm.value,
    tenantCode: brand.value?.tenantCode ?? tenantStore.code
  } as LoginData;

  const [err] = await to(userStore.login(payload));
  loading.value = false;

  if (!err) {
    await router.push('/');
  } else {
    if (captchaEnabled.value) getCode();
    ElMessage.error((err as Error)?.message ?? t('login.failed'));
  }
};

const getCode = async () => {
  try {
    const res = await getCodeImg();
    const data = res.data;
    captchaEnabled.value = data.captchaEnabled !== false;
    if (captchaEnabled.value) {
      codeUrl.value = 'data:image/png;base64,' + data.img;
      loginForm.value.uuid = data.uuid;
    }
  } catch {
    captchaEnabled.value = true;
    codeUrl.value = '';
    ElMessage.error(t('login.captchaLoadFailed'));
  }
};

onMounted(() => {
  if (showPassword.value) getCode();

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
.brand-inner { position: relative; }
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
  color: #fff;
  overflow: hidden;
  box-shadow: 0 12px 28px color-mix(in srgb, var(--color-brand-deep) 12%, transparent);

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}
.brand-logo.card {
  width: 76px;
  height: 76px;
  border-radius: 20px;
  background: linear-gradient(155deg, color-mix(in srgb, var(--color-brand-deep) 12%, transparent), color-mix(in srgb, var(--color-brand-accent) 18%, transparent));
  color: var(--color-brand-deep);
  box-shadow: 0 18px 40px color-mix(in srgb, var(--color-brand-primary) 14%, transparent);
}
.brand-logo.card img {
  object-fit: contain;
  padding: 10px;
}
.brand-logo.card.subtle {
  width: auto;
  height: auto;
  max-width: 100%;
  max-height: 112px;
  border-radius: 0;
  background: transparent;
  box-shadow: none;
}
.brand-logo.card.subtle img {
  width: auto;
  height: auto;
  max-width: 100%;
  max-height: 112px;
  padding: 0;
  object-fit: contain;
  display: block;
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
.brand-features .bullet { font-size: 10px; opacity: 0.7; }
.brand-footer { position: relative; font-size: 13px; opacity: 0.7; }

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
.card-brand-mark {
  display: flex;
  justify-content: center;
  margin-bottom: 0;
}
.desktop-only {
  display: none;
}

.captcha-row {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
}
.captcha-input { flex: 1; }
.code-img {
  width: 120px;
  height: 40px;
  cursor: pointer;
  border-radius: var(--radius-md, 8px);
  vertical-align: middle;
  flex-shrink: 0;
}
.remember-row { margin-bottom: 12px; }
.submit-row { margin-bottom: 0; }

.divider {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 20px 0 12px;
  color: var(--text-muted, #9aa0ad);
  font-size: 12px;
}
.divider::before,
.divider::after {
  content: '';
  flex: 1;
  height: 1px;
  background: var(--border-subtle, #e3e6ef);
}

.empty-state {
  text-align: center;
  padding: 24px 12px;
  color: var(--text-muted, #707784);
  background: var(--surface, #f5f7fb);
  border-radius: 12px;
  margin-top: 16px;
  font-size: 14px;
}

:deep(.el-form-item__label) {
  font-weight: 500;
  color: var(--text-primary, #1a1c1e);
}

@media (min-width: 1024px) {
  .login-page {
    grid-template-columns: 1.05fr 0.95fr;
  }
  .brand-pane { display: flex; }
  .mobile-brand { display: none; }
  .desktop-only { display: flex; }
  .form-card { padding: 36px 40px 40px; }
  :deep(.el-form-item:first-child) {
    margin-top: 0;
  }
  :deep(.el-form-item__label-wrap) {
    border-top: none;
  }
  :deep(.el-form) {
    margin-top: 26px;
  }
}
</style>
