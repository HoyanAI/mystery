import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { addRoundStores, getRound, listRoundStoreCandidates, listRoundStores, updateRoundStorePrices } from '@/api/gs/round';
import type { RoundVO, RoundStoreVO } from '@/api/gs/round/types';
import type { StoreVO } from '@/api/gs/store/types';
import { checkPermi } from '@/utils/permission';
import Roster from '../RoundRoster.vue';

vi.mock('@/api/gs/round', () => ({
  addRoundStores: vi.fn(),
  delRoundStores: vi.fn(),
  getRound: vi.fn(),
  listRoundStoreCandidates: vi.fn(),
  listRoundStores: vi.fn(),
  updateRoundStorePrices: vi.fn()
}));
vi.mock('@/api/gs/store', () => ({ addStore: vi.fn(), updateStore: vi.fn() }));
vi.mock('@/utils/permission', () => ({ checkPermi: vi.fn() }));
const { confirm, warning } = vi.hoisted(() => ({ confirm: vi.fn(async () => true), warning: vi.fn() }));
vi.mock('@/plugins/modal', () => ({ default: { confirm, msgWarning: warning, msgSuccess: vi.fn() } }));
enableAutoUnmount(afterEach);

const initialRound = { roundId: '7', projectId: '2', roundName: '测试轮次', status: 'draft' } as RoundVO;
const candidates = Array.from({ length: 12 }, (_, i) => ({
  storeId: String(i + 1),
  storeName: '测试门店' + (i + 1),
  storeCode: 'S' + (i + 1),
  city: '杭州'
} as StoreVO));
const roster = candidates.slice(0, 11).map((row) => ({ ...row, id: 'line' + row.storeId, basePrice: '99.00' } as RoundStoreVO));

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(checkPermi).mockReturnValue(true);
  vi.mocked(listRoundStoreCandidates).mockImplementation(async (_roundId, query) => {
    const page = query.pageNum ?? 1;
    const size = query.pageSize ?? 10;
    const rows = query.all ? candidates : candidates.slice((page - 1) * size, page * size);
    return { rows, total: candidates.length };
  });
});

async function openRoster(status = 'draft', currentRows: RoundStoreVO[] = []) {
  const round = { ...initialRound, status };
  vi.mocked(getRound).mockResolvedValue({ data: round } as any);
  vi.mocked(listRoundStores).mockResolvedValue({ data: currentRows } as any);
  const wrapper = mount(Roster, {
    global: {
      plugins: [ElementPlus],
      directives: { hasPermi: () => {} },
      stubs: {
        ElDrawer: {
          props: ['modelValue'],
          template: '<section v-if="modelValue"><slot name="header" titleId="roster-title" /><slot /><slot name="footer" /></section>'
        },
        ElDialog: {
          props: ['modelValue'],
          template: '<section v-if="modelValue"><slot /><slot name="footer" /></section>'
        },
        StoreEditor: true
      }
    },
    props: { round }
  });
  await flushPromises();
  const click = async (label: string) => {
    await wrapper.findAll('button').find((button) => button.text() === label)!.trigger('click');
    await flushPromises();
  };
  return { wrapper, click };
}

describe('待测门店名单', () => {
  it('全选跨页去重，取消一店，改价返回时保留已选，确认前不写名单', async () => {
    const { wrapper, click } = await openRoster();
    await click('添加门店');
    await wrapper.get<HTMLInputElement>('label[aria-label="选择测试门店1"] input').setValue(true);
    await click('全选筛选结果');
    expect(wrapper.text()).toContain('已选择 12 家门店');
    expect(wrapper.text()).toContain('本页 10 家 · 其他页 2 家');
    await wrapper.get<HTMLInputElement>('label[aria-label="选择测试门店2"] input').setValue(false);
    await wrapper.get('button.btn-next').trigger('click');
    await flushPromises();
    expect(wrapper.get<HTMLInputElement>('label[aria-label="选择测试门店12"] input').element.checked).toBe(true);
    await click('下一步');
    await wrapper.get<HTMLInputElement>('#round-bulk-price').setValue('200');
    await click('批量设置');
    await wrapper.get<HTMLInputElement>('input[aria-label="测试门店1基准价"]').setValue('180');
    await click('上一步');
    expect(wrapper.text()).toContain('已选择 11 家门店');
    await click('下一步');
    expect(wrapper.text()).toContain('已填写 11 / 11 家');
    expect(wrapper.text()).toContain('待填写 0 家');
    expect(addRoundStores).not.toHaveBeenCalled();
    await click('确认加入');
    const payload = vi.mocked(addRoundStores).mock.calls[0][1];
    expect(payload.items).toHaveLength(11);
    expect(payload.items[0]).toEqual({ storeId: '1', basePrice: '180' });
    expect(payload.items).not.toContainEqual(expect.objectContaining({ storeId: '2' }));
    expect(payload.items).toContainEqual({ storeId: '12', basePrice: '200' });
    expect(wrapper.emitted('changed')).toHaveLength(1);
  });

  it('批量改价明确选择当前页，不影响其他页的名单', async () => {
    const { wrapper, click } = await openRoster('draft', roster);
    await click('批量修改基准价');
    expect(wrapper.text()).toContain('全部名单 11 家（含其他页）');
    await wrapper.get<HTMLInputElement>('input[type="radio"][value="page"]').setValue(true);
    await wrapper.get<HTMLInputElement>('input[placeholder="请输入"]').setValue('180');
    await click('确认修改');
    const items = vi.mocked(updateRoundStorePrices).mock.calls[0][1].items;
    expect(items).toHaveLength(10);
    expect(items.every((item) => item.basePrice === '180' && item.storeId !== '11')).toBe(true);
  });

  it('执行中只可增补，提交前明确任务数量', async () => {
    const { wrapper, click } = await openRoster('running', roster);
    expect(wrapper.text()).toContain('轮次状态：执行中');
    expect(wrapper.text()).not.toContain('批量修改基准价');
    await click('增补门店');
    await click('全选筛选结果');
    await click('下一步');
    await wrapper.get<HTMLInputElement>('#round-bulk-price').setValue('200');
    await click('批量设置');
    await click('确认增补');
    expect(confirm).toHaveBeenCalledWith(expect.stringContaining('将生成 12 条待分配任务'));
    expect(addRoundStores).toHaveBeenCalledWith('7', expect.objectContaining({ expectedRoundStatus: 'running' }));
  });

  it.each(['closing', 'finished'])('轮次为 %s 时名单只读', async (status) => {
    const { wrapper } = await openRoster(status, roster);
    expect(wrapper.text()).toContain('名单仅供查看');
    expect(wrapper.text()).not.toMatch(/添加门店|增补门店|批量修改基准价|删除/);
  });
});
