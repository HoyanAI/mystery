import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus, { ElDatePicker, ElInput, ElSelect } from 'element-plus';
import { hasPermi } from '@/directive/permission';
import {
  addCompensation,
  getSettlementPending,
  getBatch,
  listBatches,
  listCompensationRoundOptions,
  listCompensationTaskOptions,
  listCompensationVisitorOptions,
  listSettlementItems,
  listSettlementRoundOptions,
  listSettlementVisitorOptions
} from '@/api/gs/settlement';
import Settlement from '../index.vue';
import SettlementBatch from '../batch.vue';

vi.mock('@/api/gs/settlement', () => ({
  addCompensation: vi.fn(),
  createBatch: vi.fn(),
  delCompensation: vi.fn(),
  getSettlementPending: vi.fn(),
  getBatch: vi.fn(),
  listBatches: vi.fn(),
  settlementBatchExportUrl: vi.fn(),
  listCompensationRoundOptions: vi.fn(),
  listCompensationTaskOptions: vi.fn(),
  listCompensationVisitorOptions: vi.fn(),
  listSettlementItems: vi.fn(),
  listSettlementRoundOptions: vi.fn(),
  listSettlementVisitorOptions: vi.fn()
}));
vi.mock('../../common/tenant', () => ({ isDefaultTenant: () => false }));
vi.mock('@/store/modules/dynamicTenant', () => ({ useDynamicTenantStore: () => tenant }));
vi.mock('@/store/modules/user', () => ({ useUserStore: () => user }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

const tenant = Vue.reactive({ tenantId: 'brand-a' });
const user = { permissions: [] as string[] };
const page = (rows: unknown[], total = rows.length) => ({ rows, total }) as any;
const roundA = { roundId: 'r-a', roundName: '品牌甲轮次' };
const roundB = { roundId: 'r-b', roundName: '品牌乙轮次' };

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  tenant.tenantId = 'brand-a';
  for (const name of ['getCurrentInstance', 'ref', 'reactive', 'computed', 'watch'] as const) vi.stubGlobal(name, Vue[name]);
  vi.stubGlobal('useRouter', () => ({ push: vi.fn() }));
});
afterEach(() => vi.unstubAllGlobals());

async function openPage(permissions: string[], rows: unknown[] = []) {
  user.permissions = permissions;
  vi.mocked(listSettlementItems).mockResolvedValue(page(rows));
  vi.mocked(listSettlementRoundOptions).mockImplementation(async () => page([tenant.tenantId === 'brand-a' ? roundA : roundB]));
  vi.mocked(listSettlementVisitorOptions).mockResolvedValue(page([{ visitorId: 'v-1', visitorName: '本品牌访员' }]));
  vi.mocked(listCompensationRoundOptions).mockResolvedValue(page([roundA]));
  const wrapper = mount(Settlement, {
    global: {
      plugins: [ElementPlus],
      directives: { hasPermi },
      config: { globalProperties: { animate: { searchAnimate: {} }, parseTime: () => '', $modal: {} } },
      stubs: {
        ElDialog: {
          props: { modelValue: Boolean },
          template: '<section v-if="modelValue"><slot /><slot name="footer" /></section>'
        },
        RightToolbar: true,
        Pagination: true
      }
    }
  });
  await flushPromises();
  return {
    wrapper,
    select: (placeholder: string) => {
      const select = wrapper.findAllComponents(ElSelect).find((option) => option.props('placeholder') === placeholder);
      expect(select).toBeDefined();
      return select!;
    }
  };
}

describe('结算条目操作列', () => {
  const task = { kind: 'task', status: 'pending' };
  const pending = { kind: 'compensation', status: 'pending' };
  const exported = { kind: 'compensation', status: 'exported' };

  it('无删除权限时，即使有待结算补偿也不显示操作列', async () => {
    const { wrapper } = await openPage(['gs:settlement:add'], [task, pending]);
    expect(wrapper.find('thead').text()).not.toContain('操作');
    expect(wrapper.text()).not.toContain('删除');
  });

  it('有权限时只对待结算补偿显示删除，筛选后无可操作行则隐藏整列', async () => {
    const { wrapper } = await openPage(['gs:settlement:remove'], [task, pending, exported]);
    expect(wrapper.find('thead').text()).toContain('操作');
    expect(wrapper.findAll('tbody tr').map(row => row.get('td:last-child').text())).toEqual(['—', '删除', '—']);

    vi.mocked(listSettlementItems).mockResolvedValue(page([task, exported]));
    await wrapper.findAll('button').find(button => button.text() === '搜索')!.trigger('click');
    await flushPromises();
    expect(wrapper.find('thead').text()).not.toContain('操作');
  });
});

describe('结算与补偿的下拉选项', () => {
  it('只有列表权限时加载条目下拉，切换品牌清除原轮次', async () => {
    const { wrapper, select } = await openPage([]);
    expect(listSettlementRoundOptions).toHaveBeenCalledOnce();
    expect(listSettlementVisitorOptions).toHaveBeenCalledOnce();
    expect(listCompensationRoundOptions).not.toHaveBeenCalled();
    expect(wrapper.findAll('button').some((button) => button.text() === '新增补偿')).toBe(false);
    select('全部轮次').vm.$emit('update:modelValue', 'r-a');
    await flushPromises();

    tenant.tenantId = 'brand-b';
    await flushPromises();

    expect(select('全部轮次').props('modelValue')).toBeUndefined();
    expect(listSettlementItems).toHaveBeenLastCalledWith(expect.objectContaining({ roundId: undefined, visitorId: undefined }));
  });

  it('搜索第 201 家及取消的任务，只加载所选任务的承接人', async () => {
    vi.mocked(listCompensationTaskOptions).mockImplementation(async ({ keyword }) => page(keyword === 'S201'
      ? [{ taskId: 't-201', storeCode: 'S201', storeName: '取消门店' }]
      : [{ taskId: 't-1', storeCode: 'S001', storeName: '已放行门店', visitorId: 'v-1', visitorName: '甲' }], 201));
    vi.mocked(listCompensationVisitorOptions).mockResolvedValue(page([{ visitorId: 'v-2', visitorName: '原访员' }]));
    const { wrapper, select } = await openPage(['gs:settlement:add']);
    await wrapper.findAll('button').find((button) => button.text() === '新增补偿')!.trigger('click');
    await flushPromises();
    const choose = async (placeholder: string, id: string) => {
      const control = select(placeholder);
      control.vm.$emit('update:modelValue', id);
      control.vm.$emit('change', id);
      await flushPromises();
    };
    await choose('搜索轮次', 'r-a');
    await choose('输入店码或店名搜索', 't-1');
    expect(select('选择承接过此任务的访问员').props('modelValue')).toBe('v-1');

    await select('输入店码或店名搜索').props('remoteMethod')!('S201');
    await flushPromises();
    expect(listCompensationTaskOptions).toHaveBeenLastCalledWith({ roundId: 'r-a', keyword: 'S201', pageNum: 1, pageSize: 30 });
    await choose('输入店码或店名搜索', 't-201');

    expect(listCompensationVisitorOptions).toHaveBeenLastCalledWith({ taskId: 't-201', keyword: '', pageNum: 1, pageSize: 30 });
    expect(select('选择承接过此任务的访问员').props('modelValue')).toBeUndefined();
    expect(addCompensation).not.toHaveBeenCalled();
  });
});

describe('结算列表与出表范围', () => {
  it('默认查待结算，允许切换历史，重置恢复待结算', async () => {
    const { wrapper, select } = await openPage([]);
    expect(listSettlementItems).toHaveBeenLastCalledWith(expect.objectContaining({ status: 'pending' }));
    const statusSelect = wrapper.findAllComponents(ElSelect).find((option) => option.props('placeholder') === '全部')!;
    statusSelect.vm.$emit('update:modelValue', 'exported');
    await wrapper.findAll('button').find(button => button.text() === '搜索')!.trigger('click');
    await flushPromises();
    expect(listSettlementItems).toHaveBeenLastCalledWith(expect.objectContaining({ status: 'exported' }));
    await wrapper.findAll('button').find(button => button.text() === '重置')!.trigger('click');
    await flushPromises();
    expect(select('全部轮次').props('modelValue')).toBeUndefined();
    expect(statusSelect.props('modelValue')).toBe('pending');
    expect(listSettlementItems).toHaveBeenLastCalledWith(expect.objectContaining({ status: 'pending' }));
  });

  it('生成汇总仅提交所选轮次，清空轮次重新汇总全部范围', async () => {
    vi.mocked(getSettlementPending).mockResolvedValue({ data: { itemCount: 8, visitorCount: 4, totalAmount: '300.00' } } as any);
    const { wrapper, select } = await openPage(['gs:settlement:export']);
    select('全部轮次').vm.$emit('update:modelValue', 'r-a');
    select('输入姓名搜索').vm.$emit('update:modelValue', 'v-1');
    await flushPromises();
    await wrapper.findAll('button').find(button => button.text() === '生成工资表')!.trigger('click');
    await flushPromises();
    expect(getSettlementPending).toHaveBeenLastCalledWith('r-a');
    expect(wrapper.text()).toContain('生成范围：品牌甲轮次');
    expect(wrapper.text()).toContain('访问员和条目类型筛选仅用于列表查询');
    expect(wrapper.text()).toContain('300.00');
    const scope = wrapper.findAllComponents(ElSelect).filter(option => option.props('placeholder') === '全部轮次').at(-1)!;
    scope.vm.$emit('update:modelValue', undefined);
    scope.vm.$emit('change', undefined);
    await flushPromises();
    expect(getSettlementPending).toHaveBeenLastCalledWith(undefined);
    expect(wrapper.text()).toContain('生成范围：全部轮次');
  });
});
describe('工资表批次查询', () => {
  it('按编号、轮次和生成时间向服务端查询，重置后恢复全部', async () => {
    vi.stubGlobal('useRoute', () => ({ query: {} }));
    vi.mocked(listBatches).mockResolvedValue(page([]));
    vi.mocked(listSettlementRoundOptions).mockResolvedValue(page([roundA]));
    user.permissions = ['gs:settlement:list'];
    const wrapper = mount(SettlementBatch, {
      global: {
        plugins: [ElementPlus],
        directives: { hasPermi },
        config: { globalProperties: { parseTime: () => '' } },
        stubs: { RightToolbar: true, Pagination: true, ElDrawer: true }
      }
    });
    await flushPromises();
    wrapper.findComponent(ElInput).vm.$emit('update:modelValue', '20261229');
    wrapper.findComponent(ElSelect).vm.$emit('update:modelValue', 'r-a');
    wrapper.findComponent(ElDatePicker).vm.$emit('update:modelValue', ['2026-12-29 00:00:00', '2026-12-29 23:59:59']);
    await wrapper.findAll('button').find((button) => button.text() === '搜索')!.trigger('click');
    await flushPromises();
    expect(listBatches).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 10, batchNo: '20261229', roundId: 'r-a', beginTime: '2026-12-29 00:00:00', endTime: '2026-12-29 23:59:59' });
    await wrapper.findAll('button').find((button) => button.text() === '重置')!.trigger('click');
    await flushPromises();
    expect(listBatches).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 10, batchNo: '', roundId: undefined, beginTime: undefined, endTime: undefined });
    expect(getBatch).not.toHaveBeenCalled();
  });
});