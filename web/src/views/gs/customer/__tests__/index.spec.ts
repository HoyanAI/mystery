import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus from 'element-plus';
import Customer from '../index.vue';

const request = vi.hoisted(() => vi.fn());
vi.mock('@/utils/request', () => ({ default: request }));
vi.mock('../../common/tenant', () => ({ isDefaultTenant: () => false }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

const prompt = vi.fn();
const msgSuccess = vi.fn();
const confirm = vi.fn().mockResolvedValue('confirm');
const customers = [
  { userId: '11', userName: '甲', status: '0' },
  { userId: '12', userName: '乙', status: '0' }
];
const store = { storeId: '21', storeCode: 'S1', storeName: '一店', city: '杭州' };

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.clearAllMocks();
  for (const name of ['getCurrentInstance', 'ref', 'reactive', 'toRefs', 'onMounted', 'computed', 'nextTick'] as const)
    vi.stubGlobal(name, Vue[name]);
  vi.stubGlobal('ElMessageBox', { prompt });
  request.mockImplementation(async ({ url }) => {
    switch (url) {
      case '/gs/customer/list':
        return { rows: customers, total: customers.length };
      case '/gs/customer/11':
        return { data: { ...customers[0], storeIds: [store.storeId] } };
      case '/gs/customer/11/storeIds':
        return { data: [store.storeId] };
      case '/gs/customer/storeOptions':
      case '/gs/store/list':
        return { rows: [store], total: 1 };
      case '/gs/customer/11/password':
      case '/gs/customer/stores':
        return {};
      default:
        throw new Error('意外请求 ' + url);
    }
  });
});
afterEach(() => {
  vi.unstubAllGlobals();
});

async function renderCustomer() {
  const wrapper = mount(Customer, {
    global: {
      plugins: [ElementPlus],
      directives: { hasPermi: () => {} },
      config: { globalProperties: { animate: { searchAnimate: {} }, parseTime: () => '', $modal: { msgSuccess, confirm } } },
      stubs: {
        ElDialog: { props: ['modelValue'], template: '<section v-if="modelValue"><slot /><slot name="footer" /></section>' },
        ElDropdown: { template: '<div><slot /><slot name="dropdown" /></div>' },
        ElDropdownMenu: { template: '<div><slot /></div>' },
        ElDropdownItem: { template: '<button><slot /></button>' },
        RightToolbar: true,
        Pagination: true
      }
    }
  });
  await flushPromises();
  const click = async (text: string) => {
    await wrapper
      .findAll('button')
      .find((btn) => btn.text() === text)!
      .trigger('click');
    await flushPromises();
  };
  request.mockClear();
  return { wrapper, click };
}

describe('客户功能权限展示', () => {
  it('只显示已开启的权限，无权限时显示占位符', async () => {
    const combinations = [
      ['0', '0', '0', '-'],
      ['1', '0', '0', '录音'],
      ['0', '1', '0', '附件'],
      ['0', '0', '1', '申诉'],
      ['1', '1', '0', '录音、附件'],
      ['1', '0', '1', '录音、申诉'],
      ['0', '1', '1', '附件、申诉'],
      ['1', '1', '1', '录音、附件、申诉']
    ];
    const rows = combinations.map(([audioAllowed, attachmentAllowed, appealAllowed], index) => ({
      ...customers[0],
      userId: String(index + 1),
      audioAllowed,
      attachmentAllowed,
      appealAllowed
    }));
    request.mockResolvedValueOnce({ rows, total: rows.length });
    const { wrapper } = await renderCustomer();
    const cells = wrapper.findAll('tbody tr').map((row) => row.findAll('td')[4].text());
    expect(cells).toEqual(combinations.map((combination) => combination[3]));
  });
});

describe('客户重置密码', () => {
  it('输入遮盖，取消不发送请求', async () => {
    const { click } = await renderCustomer();
    prompt.mockRejectedValueOnce('cancel');
    await click('重置密码');
    expect(request).not.toHaveBeenCalled();
    expect(msgSuccess).not.toHaveBeenCalled();
    expect(prompt.mock.calls[0][2].inputType).toBe('password');
  });

  it('确认只提交一次，提示不带新密码', async () => {
    const { click } = await renderCustomer();
    const value = '仅用于测试';
    prompt.mockResolvedValueOnce({ value });
    await click('重置密码');
    expect(request).toHaveBeenCalledTimes(1);
    expect(request).toHaveBeenCalledWith({ method: 'put', url: '/gs/customer/11/password', data: { password: value } });
    expect(msgSuccess).toHaveBeenCalledTimes(1);
    expect(msgSuccess).toHaveBeenCalledWith('修改成功');
  });
});

describe('客户授权按授权权限读取', () => {
  it('单户只取原授权编号和候选，默认覆盖且回填已选门店', async () => {
    const { wrapper, click } = await renderCustomer();
    await click('门店授权');
    expect(request.mock.calls.map(([config]) => config.url)).toEqual(['/gs/customer/11/storeIds', '/gs/customer/storeOptions']);
    const dialog = wrapper.get('section');
    expect(dialog.text()).toContain('已选门店 1 个');
    expect(dialog.get('tbody input[type="checkbox"]').element).toHaveProperty('checked', true);
    await click('确 定');
    expect(request).toHaveBeenCalledWith({ method: 'put', url: '/gs/customer/stores', data: { userIds: ['11'], storeIds: ['21'], mode: 'replace' } });
  });

  it('多户追加及搜索只加载授权候选，不读取客户详情', async () => {
    const { wrapper, click } = await renderCustomer();
    for (const checkbox of wrapper.findAll('tbody input[type="checkbox"]')) await checkbox.setValue(true);
    await click('批量授权');
    const dialog = wrapper.get('section');
    expect(dialog.text()).toContain('已选门店 0 个');
    await dialog.get('input[placeholder="门店编码"]').setValue('S1');
    await dialog.get('input[placeholder="门店编码"]').trigger('keyup.enter');
    await flushPromises();
    expect(request.mock.calls.map(([config]) => config.url)).toEqual(['/gs/customer/storeOptions', '/gs/customer/storeOptions']);
    expect(request).toHaveBeenLastCalledWith({
      method: 'get',
      url: '/gs/customer/storeOptions',
      params: expect.objectContaining({ storeCode: 'S1', pageNum: 1 })
    });
    await dialog.get('tbody input[type="checkbox"]').setValue(true);
    await click('确 定');
    expect(request).toHaveBeenCalledWith({
      method: 'put',
      url: '/gs/customer/stores',
      data: { userIds: ['11', '12'], storeIds: ['21'], mode: 'add' }
    });
  });

  it('普通修改仍走客户详情', async () => {
    const { click } = await renderCustomer();
    await click('修改');
    expect(request).toHaveBeenCalledTimes(1);
    expect(request).toHaveBeenCalledWith({ method: 'get', url: '/gs/customer/11' });
  });

  it('单户后台查齐其他页名称，不改变当前页和选中编号', async () => {
    const { wrapper, click } = await renderCustomer();
    const original = request.getMockImplementation()!;
    const second = { ...store, storeId: '22', storeName: '异页门店', storeCode: 'S2' };
    request.mockImplementation(async (config) => {
      if (config.url === '/gs/customer/11/storeIds') return { data: ['22'] };
      if (config.url === '/gs/customer/storeOptions') {
        return { rows: config.params.pageSize === 100 ? [store, second] : [store], total: 12 };
      }
      return original(config);
    });
    await click('门店授权');
    const dialog = wrapper.get('section');
    expect(dialog.get('.selected-store-list').text()).toContain('异页门店');
    expect(dialog.get('tbody').text()).not.toContain('异页门店');
    expect(request.mock.calls.map(([config]) => config.url)).toEqual(['/gs/customer/11/storeIds', '/gs/customer/storeOptions', '/gs/customer/storeOptions']);
    await click('确 定');
    expect(request).toHaveBeenCalledWith({ method: 'put', url: '/gs/customer/stores', data: { userIds: ['11'], storeIds: ['22'], mode: 'replace' } });
  });

  it('跨候选搜索保留已有授权编号，移除右侧门店同步复选框并按实际范围覆盖', async () => {
    const { wrapper, click } = await renderCustomer();
    const original = request.getMockImplementation()!;
    request.mockImplementation(async (config) => {
      if (config.url === '/gs/customer/11/storeIds') return { data: ['21', '99'] };
      if (config.url === '/gs/customer/storeOptions' && config.params.storeCode === 'S2') {
        return { rows: [{ ...store, storeId: '22', storeCode: 'S2', storeName: '二店' }], total: 1 };
      }
      return original(config);
    });
    await click('门店授权');
    const dialog = wrapper.get('section');
    expect(dialog.text()).toContain('门店 ID：99');
    expect(dialog.text()).toContain('已选门店 2 个');
    await dialog.get('input[placeholder="门店编码"]').setValue('S2');
    await dialog.get('input[placeholder="门店编码"]').trigger('keyup.enter');
    await flushPromises();
    await dialog.get('tbody input[type="checkbox"]').setValue(true);
    expect(dialog.text()).toContain('已选门店 3 个');
    const items = dialog.findAll('.selected-store');
    await items
      .find((item) => item.text().includes('二店'))!
      .get('button')
      .trigger('click');
    expect(dialog.get('tbody input[type="checkbox"]').element).toHaveProperty('checked', false);
    await items
      .find((item) => item.text().includes('门店 ID：99'))!
      .get('button')
      .trigger('click');
    await click('确 定');
    expect(request).toHaveBeenCalledWith({ method: 'put', url: '/gs/customer/stores', data: { userIds: ['11'], storeIds: ['21'], mode: 'replace' } });
  });

  it('移除方式仅提交选中的门店', async () => {
    const { wrapper, click } = await renderCustomer();
    await click('门店授权');
    const dialog = wrapper.get('section');
    await dialog.get('input[type="radio"][value="remove"]').setValue(true);
    expect(dialog.text()).toContain('从所选账号的现有授权中移除这些门店');
    await click('确 定');
    expect(request).toHaveBeenCalledWith({ method: 'put', url: '/gs/customer/stores', data: { userIds: ['11'], storeIds: ['21'], mode: 'remove' } });
  });
});
