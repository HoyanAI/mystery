import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import { createI18n } from 'vue-i18n';
import ElementPlus from 'element-plus';
import Login from '../login.vue';
import RootLogin from '../tenant/root/login.vue';
import en from '@/lang/en_US';
import zh from '@/lang/zh_CN';

const mocks = vi.hoisted(() => ({ login: vi.fn(), push: vi.fn(), language: vi.fn() }));
vi.mock('@/store/modules/user', () => ({ useUserStore: () => ({ login: mocks.login }) }));
vi.mock('@/store/modules/app', () => ({ useAppStore: () => ({ language: 'zh_CN', changeLanguage: mocks.language }) }));
vi.mock('@/store/modules/tenant', () => ({ useTenantStore: () => ({ brand: { loginMode: 'PASSWORD_ONLY', tenantCode: 'root' }, code: 'root' }) }));
vi.mock('@/api/login', () => ({
  getCodeImg: async () => ({ data: { captchaEnabled: true, img: '', uuid: 'qa' } }),
  getTenantList: async () => ({ data: { tenantEnabled: false } })
}));
vi.mock('@/utils/tenant', () => ({ resolveTenantCode: () => 'root' }));
vi.mock('@/views/tenant/_shared/SsoButtons.vue', () => ({ default: { template: '<div />' } }));
vi.mock('vue-router', () => ({ useRouter: () => ({ push: mocks.push }) }));
// Node SSR exposes this CJS dependency as { default: Schema }; use the real
// constructor, matching Vite's browser dependency interop (no validation stub).
vi.mock('async-validator', async original => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

beforeEach(() => {
  localStorage.clear();
  vi.stubGlobal('getCurrentInstance', Vue.getCurrentInstance);
  vi.stubGlobal('useRouter', () => ({ push: mocks.push }));
  vi.stubGlobal('computed', Vue.computed);
  vi.stubGlobal('ElMessage', { success: vi.fn() });
});

describe.each([['default', Login], ['tenant root', RootLogin]])('%s login language', (_, component) => {
  it('hides the language switch while keeping localized labels and validation', async () => {
    const i18n = createI18n({ legacy: false, locale: 'zh_CN', messages: { en_US: en, zh_CN: zh } });
    const wrapper = mount(component, { global: { plugins: [i18n, ElementPlus] } });
    await flushPromises();
    expect(wrapper.findComponent({ name: 'ElForm' }).vm.fields.length).toBeGreaterThanOrEqual(3);
    expect(wrapper.find('.login-language').exists()).toBe(false);
    expect(wrapper.find('.lang-select--style').exists()).toBe(false);
    expect(wrapper.text()).toContain('用户名');
    i18n.global.locale.value = 'en_US';
    await Vue.nextTick();
    await flushPromises();
    expect(wrapper.text()).toContain('Username');
    expect(wrapper.find('.lang-select--style').exists()).toBe(false);
    expect(wrapper.text()).toContain('Remember me');
    const submit = wrapper.findAll('button').find(b => b.text() === 'Login');
    await submit!.trigger('click');
    await flushPromises();
    await vi.waitFor(() => {
      expect(wrapper.text()).toContain('Please enter your account');
      expect(wrapper.text()).toContain('Please enter a verification code');
    });
    expect(mocks.login).not.toHaveBeenCalled();
    wrapper.unmount();
  });
});
