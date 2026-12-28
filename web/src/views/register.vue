<template>
  <div class="register-page">
    <!-- 左侧品牌区（桌面可见） -->
    <aside class="brand-pane">
      <div class="brand-inner">
        <div class="brand-logo">S1</div>
        <h1 class="brand-title">{{ title || '神秘访客管理系统' }}</h1>
        <p class="brand-tagline">创建你的管理员账号</p>
        <ul class="brand-features">
          <li><span class="bullet">◆</span>快速创建团队账号</li>
          <li><span class="bullet">◆</span>5 分钟完成初始化</li>
          <li><span class="bullet">◆</span>数据独立隔离</li>
        </ul>
      </div>
      <div class="brand-footer">© {{ year }} 神秘访客管理系统. All rights reserved.</div>
    </aside>

    <!-- 右侧注册表单 -->
    <main class="form-pane">
      <div class="form-wrapper">
        <!-- 移动端品牌头 -->
        <div class="mobile-brand">
          <div class="brand-logo sm">S1</div>
          <h1>{{ title || '神秘访客管理系统' }}</h1>
          <p>创建你的管理员账号</p>
        </div>

        <div class="form-card">
          <header class="form-header">
            <div class="form-header-row">
              <div>
                <h2>创建账号</h2>
                <p>填写信息完成注册</p>
              </div>
              <lang-select />
            </div>
          </header>

          <el-form ref="registerRef" :model="registerForm" :rules="registerRules" class="register-form" label-position="top">
            <el-form-item v-if="tenantEnabled" prop="tenantId">
              <el-select v-model="registerForm.tenantId" filterable :placeholder="proxy.$t('register.selectPlaceholder')" style="width: 100%">
                <el-option v-for="item in tenantList" :key="item.tenantId" :label="item.companyName" :value="item.tenantId"> </el-option>
                <template #prefix><svg-icon icon-class="company" class="el-input__icon input-icon" /></template>
              </el-select>
            </el-form-item>
            <el-form-item prop="username">
              <el-input v-model="registerForm.username" type="text" size="large" auto-complete="off" :placeholder="proxy.$t('register.username')">
                <template #prefix><svg-icon icon-class="user" class="el-input__icon input-icon" /></template>
              </el-input>
            </el-form-item>
            <el-form-item prop="password">
              <el-input
                v-model="registerForm.password"
                type="password"
                size="large"
                auto-complete="off"
                :placeholder="proxy.$t('register.password')"
                @keyup.enter="handleRegister"
              >
                <template #prefix><svg-icon icon-class="password" class="el-input__icon input-icon" /></template>
              </el-input>
            </el-form-item>
            <el-form-item prop="confirmPassword">
              <el-input
                v-model="registerForm.confirmPassword"
                type="password"
                size="large"
                auto-complete="off"
                :placeholder="proxy.$t('register.confirmPassword')"
                @keyup.enter="handleRegister"
              >
                <template #prefix><svg-icon icon-class="password" class="el-input__icon input-icon" /></template>
              </el-input>
            </el-form-item>
            <el-form-item v-if="captchaEnabled" prop="code">
              <div class="captcha-row">
                <el-input
                  v-model="registerForm.code"
                  size="large"
                  auto-complete="off"
                  :placeholder="proxy.$t('register.code')"
                  class="captcha-input"
                  @keyup.enter="handleRegister"
                >
                  <template #prefix><svg-icon icon-class="validCode" class="el-input__icon input-icon" /></template>
                </el-input>
                <img :src="codeUrl" class="register-code-img" @click="getCode" alt="captcha" />
              </div>
            </el-form-item>
            <el-form-item style="width: 100%">
              <el-button :loading="loading" size="large" type="primary" style="width: 100%" @click.prevent="handleRegister">
                <span v-if="!loading">{{ proxy.$t('register.register') }}</span>
                <span v-else>{{ proxy.$t('register.registering') }}</span>
              </el-button>
            </el-form-item>
            <div class="switch-login">
              <router-link class="link-type" :to="'/login'">{{ proxy.$t('register.switchLoginPage') }}</router-link>
            </div>
          </el-form>
        </div>
      </div>
    </main>
  </div>
</template>

<script setup lang="ts">
import { getCodeImg, register, getTenantList } from '@/api/login';
import { RegisterForm, TenantVO } from '@/api/types';
import { resolveTenantCode } from '@/utils/tenant';
import { to } from 'await-to-js';
import { useI18n } from 'vue-i18n';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const title = import.meta.env.VITE_APP_TITLE;
const router = useRouter();

const { t } = useI18n();

const year = new Date().getFullYear();

const registerForm = ref<RegisterForm>({
  tenantId: '',
  username: '',
  password: '',
  confirmPassword: '',
  code: '',
  uuid: '',
  userType: 'sys_user'
});

// 租户开关
const tenantEnabled = ref(true);

const equalToPassword = (rule: any, value: string, callback: any) => {
  if (registerForm.value.password !== value) {
    callback(new Error(t('register.rule.confirmPassword.equalToPassword')));
  } else {
    callback();
  }
};

const registerRules: ElFormRules = {
  tenantId: [{ required: true, trigger: 'blur', message: t('register.rule.tenantId.required') }],
  username: [
    { required: true, trigger: 'blur', message: t('register.rule.username.required') },
    { min: 2, max: 20, message: t('register.rule.username.length', { min: 2, max: 20 }), trigger: 'blur' }
  ],
  password: [
    { required: true, trigger: 'blur', message: t('register.rule.password.required') },
    { min: 5, max: 20, message: t('register.rule.password.length', { min: 5, max: 20 }), trigger: 'blur' },
    { pattern: /^[^<>"'|\\]+$/, message: t('register.rule.password.pattern', { strings: '< > " \' \\ |' }), trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, trigger: 'blur', message: t('register.rule.confirmPassword.required') },
    { required: true, validator: equalToPassword, trigger: 'blur' }
  ],
  code: [{ required: true, trigger: 'change', message: t('register.rule.code.required') }]
};
const codeUrl = ref('');
const loading = ref(false);
const captchaEnabled = ref(true);
const registerRef = ref<ElFormInstance>();
// 租户列表
const tenantList = ref<TenantVO[]>([]);

const handleRegister = () => {
  registerRef.value?.validate(async (valid: boolean) => {
    if (valid) {
      loading.value = true;
      const [err] = await to(register(registerForm.value));
      if (!err) {
        const username = registerForm.value.username;
        await ElMessageBox.alert('<span style="color: red; ">' + t('register.registerSuccess', { username }) + '</font>', '系统提示', {
          app: undefined,
          dangerouslyUseHTMLString: true,
          type: 'success'
        });
        await router.push('/login');
      } else {
        loading.value = false;
        if (captchaEnabled.value) {
          getCode();
        }
      }
    }
  });
};

const getCode = async () => {
  const res = await getCodeImg();
  const { data } = res;
  captchaEnabled.value = data.captchaEnabled === undefined ? true : data.captchaEnabled;
  if (captchaEnabled.value) {
    codeUrl.value = 'data:image/png;base64,' + data.img;
    registerForm.value.uuid = data.uuid;
  }
};

const initTenantList = async () => {
  const { data } = await getTenantList(false);
  tenantEnabled.value = data.tenantEnabled === undefined ? true : data.tenantEnabled;
  if (tenantEnabled.value) {
    tenantList.value = data.voList;
    if (tenantList.value != null && tenantList.value.length !== 0) {
      registerForm.value.tenantId = tenantList.value[0].tenantId;
    }
  }
};

onMounted(() => {
  getCode();
  // /auth/tenant/list 后端限定 X-Tenant-Code=root，非 root 子域不需要下拉
  if (resolveTenantCode() === 'root') initTenantList();
});
</script>

<style lang="scss" scoped>
.register-page {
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
  background: linear-gradient(155deg, var(--color-brand-deep) 0%, var(--color-brand-primary) 55%, var(--color-brand-primary) 100%);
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
  background: linear-gradient(155deg, var(--color-brand-deep), var(--color-brand-primary));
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
.form-header-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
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

.input-icon {
  height: 39px;
  width: 14px;
  margin-left: 0;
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
.register-code-img {
  width: 120px;
  height: 40px;
  cursor: pointer;
  border-radius: var(--radius-md, 8px);
  flex-shrink: 0;
}

.switch-login {
  text-align: right;
  font-size: 14px;
  margin-top: -8px;

  .link-type {
    color: var(--el-color-primary);
    text-decoration: none;

    &:hover {
      text-decoration: underline;
    }
  }
}

:deep(.lang-select--style) {
  line-height: 0;
  color: var(--text-muted, #707784);
}

/* 桌面分屏 */
@media (min-width: 1024px) {
  .register-page {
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
