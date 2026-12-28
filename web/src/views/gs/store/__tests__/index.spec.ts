import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus from 'element-plus';
import { getStore, listStore, updateStore } from '@/api/gs/store';
import { checkPermi } from '@/utils/permission';
import Store from '../index.vue';

vi.mock('@/api/gs/store', () => ({
  listStore: vi.fn(),
  getStore: vi.fn(),
  updateStore: vi.fn(),
  STORE_IMPORT_URL: '/gs/store/importData'
}));
vi.mock('@/utils/permission', () => ({ checkPermi: vi.fn() }));
vi.mock('@/utils/request', () => ({ globalHeaders: () => ({}) }));
vi.mock('../../common/tenant', () => ({ isDefaultTenant: () => false }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.clearAllMocks();
  for (const name of ['getCurrentInstance', 'ref', 'reactive', 'toRefs', 'onMounted', 'computed'] as const) vi.stubGlobal(name, Vue[name]);
});
afterEach(() => {
  vi.unstubAllGlobals();
});

describe('门店行内修改', () => {
  it.each([false, true])('详情查询权为 %s 时按权限回填，取消不污染列表', async (canQuery) => {
    const row = { storeId: '42', storeCode: 'S1', storeName: '一店', city: '杭州', address: '列表地址', status: '1', remark: '备注' };
    vi.mocked(listStore).mockResolvedValue({ rows: [row], total: 1 } as any);
    vi.mocked(getStore).mockResolvedValue({ data: { ...row, address: '最新地址' } } as any);
    vi.mocked(checkPermi).mockImplementation((permissions) => canQuery && permissions.includes('gs:store:query'));

    const wrapper = mount(Store, {
      global: {
        plugins: [ElementPlus],
        directives: { hasPermi: () => {} },
        config: { globalProperties: { animate: { searchAnimate: {} }, parseTime: () => '' } },
        stubs: {
          ElDialog: { props: ['modelValue'], template: '<section class="test-dialog" v-if="modelValue"><slot /><slot name="footer" /></section>' },
          'i-ep-upload-filled': true,
          RightToolbar: true,
          Pagination: true
        }
      }
    });
    await flushPromises();
    const edit = wrapper.findAll('button').find((btn) => btn.text() === '修改')!;
    await edit.trigger('click');
    await flushPromises();

    expect(getStore).toHaveBeenCalledTimes(canQuery ? 1 : 0);
    if (canQuery) expect(getStore).toHaveBeenCalledWith(row.storeId);
    const dialog = wrapper.get('.test-dialog');
    expect(dialog.get<HTMLInputElement>('input[placeholder="请输入门店编码"]').element.value).toBe(row.storeCode);
    expect(dialog.get<HTMLTextAreaElement>('textarea').element.value).toBe(row.remark);
    const address = dialog.get<HTMLInputElement>('input[placeholder="请输入地址"]');
    expect(address.element.value).toBe(canQuery ? '最新地址' : '列表地址');
    await address.setValue('取消的草稿');
    expect(row.address).toBe('列表地址');
    const cancel = dialog.findAll('.dialog-footer button').find((button) => button.text().replace(/\s/g, '') === '取消')!;
    await cancel.trigger('click');
    expect(wrapper.find('.test-dialog').exists()).toBe(false);
    expect(updateStore).not.toHaveBeenCalled();
    expect(row.address).toBe('列表地址');
  });
});
