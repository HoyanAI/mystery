import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import { reactive } from 'vue';
import ReviewReturnNotice from '../components/ReviewReturnNotice.vue';

const user = reactive({ tenantId: '000000', permissions: [] as string[] });
const tenant = reactive({ tenantId: 'brand-a' });
const route = { path: '/index' };
const push = vi.fn();
const getCount = vi.fn();
vi.mock('@/store/modules/user', () => ({ useUserStore: () => user }));
vi.mock('@/store/modules/dynamicTenant', () => ({ useDynamicTenantStore: () => tenant }));
vi.mock('@/api/gs/review', () => ({ getPendingReturnCount: () => getCount() }));
vi.mock('vue-router', () => ({ useRoute: () => route, useRouter: () => ({ push }) }));

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] });
  vi.spyOn(document, 'hidden', 'get').mockReturnValue(false);
  user.tenantId = '000000';
  user.permissions = ['gs:review:list', 'gs:review:judge'];
  tenant.tenantId = 'brand-a';
  route.path = '/index';
  push.mockReset();
  getCount.mockReset().mockResolvedValue({ data: 3 });
});
afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

const renderNotice = () => mount(ReviewReturnNotice, {
  global: { stubs: { ElButton: { template: '<button><slot /></button>' } } }
});

describe('审核退回全局提醒', () => {
  it('只有已切品牌且同时具备审核列表与判定权限的员工才查询，撤权后清空', async () => {
    tenant.tenantId = '';
    const wrapper = renderNotice();
    user.tenantId = 'brand-a';
    tenant.tenantId = 'brand-a';
    await flushPromises();
    user.tenantId = '000000';
    user.permissions = ['gs:review:list'];
    await flushPromises();
    user.permissions = ['gs:review:judge'];
    await flushPromises();
    expect(getCount).not.toHaveBeenCalled();
    user.permissions = ['gs:review:list', 'gs:review:judge'];
    await flushPromises();
    expect(wrapper.text()).toBe('审核退回待处理 3');
    user.permissions = [];
    await flushPromises();
    expect(wrapper.find('button').exists()).toBe(false);
    await vi.advanceTimersByTimeAsync(60_000);
    expect(getCount).toHaveBeenCalledOnce();
  });

  it('其他页面跳到待处理列表，已在工作台时就地重查', async () => {
    const wrapper = renderNotice();
    await flushPromises();
    await wrapper.get('button').trigger('click');
    expect(push).toHaveBeenCalledWith({ path: '/gs-review/workbench', query: { pendingReturn: '1' } });
    route.path = '/gs-review/workbench';
    const shown = vi.fn();
    window.addEventListener('gs:show-review-returns', shown, { once: true });
    await wrapper.get('button').trigger('click');
    expect(shown).toHaveBeenCalledOnce();
    expect(push).toHaveBeenCalledOnce();
  });

  it('切换品牌时马上清除历史数量，丢弃旧品牌延迟返回的结果', async () => {
    const wrapper = renderNotice();
    await flushPromises();
    let resolveOld!: (value: { data: number }) => void;
    getCount.mockReturnValueOnce(new Promise((resolve) => { resolveOld = resolve; }));
    window.dispatchEvent(new Event('gs:refresh-review-returns'));
    getCount.mockResolvedValueOnce({ data: 0 });
    tenant.tenantId = 'brand-b';
    await flushPromises();
    expect(wrapper.text()).toBe('');
    resolveOld({ data: 5 });
    await flushPromises();
    expect(wrapper.text()).toBe('');
    expect(getCount).toHaveBeenCalledTimes(3);
  });

  it('可见时每分钟刷新，回到页面和处理后即时更新，卸载后停止', async () => {
    const wrapper = renderNotice();
    await vi.advanceTimersByTimeAsync(60_000);
    expect(getCount).toHaveBeenCalledTimes(2);
    const hidden = vi.spyOn(document, 'hidden', 'get').mockReturnValue(true);
    await vi.advanceTimersByTimeAsync(60_000);
    expect(getCount).toHaveBeenCalledTimes(2);
    hidden.mockReturnValue(false);
    document.dispatchEvent(new Event('visibilitychange'));
    expect(getCount).toHaveBeenCalledTimes(3);
    getCount.mockResolvedValueOnce({ data: 0 });
    window.dispatchEvent(new Event('gs:refresh-review-returns'));
    await flushPromises();
    expect(wrapper.text()).toBe('');
    wrapper.unmount();
    await vi.advanceTimersByTimeAsync(60_000);
    window.dispatchEvent(new Event('gs:refresh-review-returns'));
    expect(getCount).toHaveBeenCalledTimes(4);
  });
});
