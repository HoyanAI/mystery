import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import ElementPlus, { ElSelect, ElTable } from 'element-plus';
import * as Vue from 'vue';
import {
  batchInvite,
  inviteVisitors,
  listCandidates,
  listDispatchRoundOptions,
  listDispatchTasks,
  listInvitations,
  selectInvitation
} from '@/api/gs/dispatch';
import type { RoundVO } from '@/api/gs/round/types';
import type { TaskVO } from '@/api/gs/task/types';
import { checkPermi } from '@/utils/permission';
import Dispatch from '../index.vue';

vi.mock('@/api/gs/dispatch', () => ({
  listDispatchRoundOptions: vi.fn(),
  listDispatchTasks: vi.fn(),
  listCandidates: vi.fn(),
  listInvitations: vi.fn(),
  inviteVisitors: vi.fn(),
  batchInvite: vi.fn(),
  selectInvitation: vi.fn()
}));
vi.mock('@/utils/permission', () => ({ checkPermi: vi.fn() }));
vi.mock('../../common/tenant', () => ({ isDefaultTenant: () => false }));

const round = { roundId: '9876543210987654321', roundName: '十二月巡检', status: 'running' } as RoundVO;
const tasks = ['长宁店', '浦东店', '黄浦店'].map(
  (storeName, i) =>
    ({
      roundId: round.roundId,
      taskId: '210000000000000000' + i,
      storeName,
      storeCode: 'SH' + i,
      city: '上海市',
      status: 'unassigned'
    }) as TaskVO
);
const visitors = ['访员甲', '访员乙', '已承接访员'].map((nickName, i) => ({
  visitorId: 'V' + i,
  nickName,
  authStatus: 'verified',
  repeatBlocked: i === 2
}));
const modal = { confirm: vi.fn(), msgSuccess: vi.fn(), msgError: vi.fn(), msgWarning: vi.fn() };

enableAutoUnmount(afterEach);
afterEach(() => {
  vi.unstubAllGlobals();
});
beforeEach(() => {
  vi.resetAllMocks();
  for (const name of ['computed', 'getCurrentInstance', 'onMounted', 'reactive', 'ref', 'watch', 'nextTick'] as const) {
    vi.stubGlobal(name, Vue[name]);
  }
  modal.confirm.mockResolvedValue(true);
  vi.mocked(listDispatchRoundOptions).mockResolvedValue({ rows: [round], total: 1 });
  vi.mocked(listDispatchTasks).mockResolvedValue({ rows: tasks, total: tasks.length });
  vi.mocked(listCandidates).mockResolvedValue({ rows: visitors, total: visitors.length } as any);
  vi.mocked(listInvitations).mockResolvedValue({ data: [] } as any);
});

async function open(invite = true, embedded = true) {
  vi.mocked(checkPermi).mockImplementation((codes) => codes.includes('gs:dispatch:list') || (invite && codes.includes('gs:dispatch:invite')));
  const wrapper = mount(Dispatch, {
    props: embedded ? { round } : {},
    global: {
      plugins: [ElementPlus],
      config: { globalProperties: { $modal: modal } },
      directives: {
        hasPermi: {
          mounted: (el, { value }) => {
            if (!checkPermi(value)) el.remove();
          }
        }
      },
      stubs: {
        ElDrawer: { props: ['modelValue'], template: '<section v-if="modelValue"><slot /><slot name="footer" /></section>' },
        Pagination: { template: "<button @click=\"$emit('update:page', 2); $emit('pagination')\">下一页</button>" }
      }
    }
  });
  await flushPromises();
  const button = (label: string) =>
    (label === '发送邀请' && wrapper.find('section').exists() ? wrapper.findAll('section button') : wrapper.findAll('button')).find((b) =>
      b.text().trim().startsWith(label)
    )!;
  const click = async (label: string) => {
    await button(label).trigger('click');
    await flushPromises();
  };
  const stores = () => wrapper.findAll<HTMLInputElement>('.dispatch-tasks tbody input[type="checkbox"]');
  return { wrapper, button, click, stores };
}

describe('派店筛选和批量邀请', () => {
  it('筛选城市与店名或编码时回到第一页，重置后仍限定当前轮次', async () => {
    vi.mocked(listDispatchTasks).mockResolvedValue({ rows: tasks, total: 12 });
    const { wrapper, click } = await open();
    await click('下一页');
    expect(listDispatchTasks).toHaveBeenLastCalledWith(expect.objectContaining({ pageNum: 2 }));
    const [city, keyword] = wrapper.findAll('.task-filters .el-input__inner');
    await city.setValue('上海');
    await keyword.setValue('SH');
    await wrapper.get('form.task-filters').trigger('submit');
    await flushPromises();
    expect(listDispatchTasks).toHaveBeenLastCalledWith(
      expect.objectContaining({
        roundId: round.roundId,
        pageNum: 1,
        stage: 'all',
        city: '上海',
        keyword: 'SH'
      })
    );
    await click('重置');
    const query = vi.mocked(listDispatchTasks).mock.lastCall![0];
    expect(query.roundId).toBe(round.roundId);
    expect(query.city).toBeFalsy();
    expect(query.keyword).toBeFalsy();
  });

  it('跨页勾选两家店后只邀请最后选定的访问员，取消确认不发邀，成功不直接承接', async () => {
    vi.mocked(listDispatchTasks).mockImplementation(async ({ pageNum }) => ({
      rows: pageNum === 1 ? tasks.slice(0, 2) : tasks.slice(2),
      total: 11
    }));
    const taskIds = [tasks[0].taskId, tasks[2].taskId];
    vi.mocked(batchInvite).mockResolvedValue({ data: taskIds.map((taskId) => ({ taskId, success: true })) } as any);
    const { wrapper, click, stores, button } = await open();
    await stores()[0].setValue(true);
    await click('下一页');
    await stores()[0].setValue(true);
    await click('批量派店');
    expect(listCandidates).toHaveBeenCalledWith(expect.objectContaining({ taskId: taskIds[0] }));
    expect(listInvitations).not.toHaveBeenCalled();
    const candidates = wrapper.findAll<HTMLInputElement>('section input[type="radio"]');
    expect(candidates[2].element.disabled).toBe(true);
    await candidates[0].setValue(true);
    await candidates[1].setValue(true);
    modal.confirm.mockRejectedValueOnce('cancel');
    await click('发送邀请');
    expect(modal.confirm).toHaveBeenCalledOnce();
    expect(batchInvite).not.toHaveBeenCalled();
    await click('发送邀请');
    expect(batchInvite).toHaveBeenCalledOnce();
    expect(batchInvite).toHaveBeenCalledWith({ roundId: round.roundId, taskIds, visitorId: 'V1' });
    expect(selectInvitation).not.toHaveBeenCalled();
    expect(inviteVisitors).not.toHaveBeenCalled();
    expect(wrapper.emitted('changed')).toHaveLength(1);
    expect(button('批量派店').element.disabled).toBe(true);
  });

  it('跨筛选选择后能从抽屉移除首家店，发送时只带剩余门店', async () => {
    vi.mocked(listDispatchTasks)
      .mockResolvedValueOnce({ rows: tasks.slice(0, 2), total: 2 })
      .mockResolvedValueOnce({ rows: [tasks[2]], total: 1 });
    vi.mocked(batchInvite).mockResolvedValue({ data: [{ taskId: tasks[2].taskId, success: true }] } as any);
    const { wrapper, click, stores } = await open();
    await stores()[0].setValue(true);
    await wrapper.get('input[placeholder="门店名称或编码"]').setValue('黄浦');
    await wrapper.get('form.task-filters').trigger('submit');
    await flushPromises();
    await stores()[0].setValue(true);
    await click('批量派店');
    expect(wrapper.get('section .batch-stores').text()).toContain('长宁店');
    expect(wrapper.get('section .batch-stores').text()).toContain('黄浦店');
    await wrapper.get('section .batch-stores .el-tag__close').trigger('click');
    expect(wrapper.get('section .batch-stores').text()).not.toContain('长宁店');
    await wrapper.get('section input[type="radio"]').setValue(true);
    await click('发送邀请');
    expect(batchInvite).toHaveBeenCalledWith({ roundId: round.roundId, taskIds: [tasks[2].taskId], visitorId: 'V0' });
  });

  it('部分失败时标明原因，重试只发送失败门店', async () => {
    vi.mocked(batchInvite).mockResolvedValue({
      data: [
        { taskId: tasks[2].taskId, success: false, message: '已有有效邀请' },
        { taskId: tasks[0].taskId, success: true }
      ]
    } as any);
    const { wrapper, stores, click } = await open();
    await stores()[0].setValue(true);
    await stores()[2].setValue(true);
    await click('批量派店');
    await wrapper.get('section input[type="radio"]').setValue(true);
    await click('发送邀请');
    expect(wrapper.text()).toContain('已有有效邀请');
    expect(stores().map((box) => box.element.checked)).toEqual([false, false, true]);
    expect(wrapper.emitted('changed')).toHaveLength(1);
    vi.mocked(batchInvite).mockResolvedValueOnce({ data: [{ taskId: tasks[2].taskId, success: true }] } as any);
    await wrapper.findAll('section input[type="radio"]')[1].setValue(true);
    await click('发送邀请');
    expect(batchInvite).toHaveBeenCalledTimes(2);
    expect(batchInvite).toHaveBeenLastCalledWith({ roundId: round.roundId, taskIds: [tasks[2].taskId], visitorId: 'V1' });
    expect(stores().every((box) => !box.element.checked)).toBe(true);
  });

  it('超过一批时按原顺序发送，后续请求失败时保留未确认结果的门店', async () => {
    const rows = Array.from({ length: 101 }, (_, i) => ({ ...tasks[0], taskId: String(i + 1), storeName: '分店' + (i + 1) }));
    vi.mocked(batchInvite)
      .mockResolvedValueOnce({ data: rows.slice(0, 100).map(({ taskId }) => ({ taskId, success: true })) } as any)
      .mockRejectedValueOnce(new Error('timeout'));
    const { wrapper, click } = await open();
    const table = wrapper.getComponent(ElTable);
    rows.forEach((row) => table.vm.toggleRowSelection(row, true));
    await flushPromises();
    await click('批量派店');
    await wrapper.get('section input[type="radio"]').setValue(true);
    await click('发送邀请');
    expect(batchInvite).toHaveBeenCalledTimes(2);
    expect(vi.mocked(batchInvite).mock.calls[0][0].taskIds).toHaveLength(100);
    expect(vi.mocked(batchInvite).mock.calls[1][0].taskIds).toEqual(['101']);
    expect(table.vm.getSelectionRows().map((row: TaskVO) => row.taskId)).toEqual(['101']);
    expect(wrapper.text()).toContain('未确认发送结果');
    expect(wrapper.emitted('changed')).toHaveLength(1);
  });

  it('未知批量发送结果必须先核对该店邀请记录再重试', async () => {
    vi.mocked(batchInvite).mockRejectedValueOnce(new Error('timeout'));
    const { wrapper, click, stores, button } = await open();
    await stores()[0].setValue(true);
    await click('批量派店');
    await wrapper.get('section input[type="radio"]').setValue(true);
    await click('发送邀请');
    expect(button('发送邀请').element.disabled).toBe(true);
    await click('核对邀请记录');
    expect(listInvitations).toHaveBeenCalledWith(tasks[0].taskId);
    expect(button('发送邀请').element.disabled).toBe(false);
    expect(wrapper.text()).toContain('可重试');
    vi.mocked(batchInvite).mockResolvedValueOnce({ data: [{ taskId: tasks[0].taskId, success: true }] } as any);
    await click('发送邀请');
    expect(batchInvite).toHaveBeenCalledTimes(2);
    expect(stores()[0].element.checked).toBe(false);
  });

  it('仅列表权限不提供多选和批量派店', async () => {
    const { wrapper, stores } = await open(false);
    expect(wrapper.text()).toContain('长宁店');
    expect(wrapper.text()).not.toContain('批量派店');
    expect(stores()).toHaveLength(0);
  });

  it('全部任务中不能选择已承接门店，切换轮次清空上轮选择', async () => {
    const { wrapper, stores, button } = await open(true, false);
    async function changeRound(id: string) {
      const select = wrapper.getComponent(ElSelect);
      select.vm.$emit('update:modelValue', id);
      select.vm.$emit('change', id);
      await flushPromises();
    }
    await changeRound(String(round.roundId));
    vi.mocked(listDispatchTasks).mockResolvedValueOnce({ rows: [tasks[0], { ...tasks[1], status: 'ready' }], total: 2 });
    await button('全部').trigger('click');
    await flushPromises();
    expect(stores()[1].element.disabled).toBe(true);
    await stores()[0].setValue(true);
    expect(button('批量派店').element.disabled).toBe(false);
    await changeRound('R2');
    expect(button('批量派店').element.disabled).toBe(true);
  });

  it('按服务返回的全量阶段数显示统计，点击阶段回到第一页并保持城市门店条件', async () => {
    vi.mocked(listDispatchTasks).mockResolvedValue({ rows: tasks, total: 13, stageCounts: { unassigned: 8, awaiting_reply: 5 } });
    const { wrapper, click } = await open();
    expect(wrapper.get('.dispatch-stages').text()).toContain('待访问员回复5');
    await wrapper.get('input[placeholder="门店名称或编码"]').setValue('浦东');
    await wrapper.get('form.task-filters').trigger('submit');
    await flushPromises();
    await click('下一页');
    await click('待访问员回复');
    expect(listDispatchTasks).toHaveBeenLastCalledWith(expect.objectContaining({ stage: 'awaiting_reply', pageNum: 1, keyword: '浦东' }));
  });

  it('单店部分失败时保留失败项，重新发送只包含该访问员', async () => {
    vi.mocked(inviteVisitors).mockResolvedValueOnce({
      data: [{ visitorId: 'V0', success: true }, { visitorId: 'V1', success: false, message: '请重试' }]
    } as any).mockResolvedValueOnce({ data: [{ visitorId: 'V1', success: true }] } as any);
    const { wrapper, click } = await open();
    await click('发送邀请');
    const candidates = () => wrapper.findAll<HTMLInputElement>('section tbody input[type="checkbox"]');
    await candidates()[0].setValue(true);
    await candidates()[1].setValue(true);
    await click('发送邀请');
    expect(candidates()[0].element.checked).toBe(false);
    expect(candidates()[1].element.checked).toBe(true);
    await click('发送邀请');
    expect(inviteVisitors).toHaveBeenLastCalledWith({ taskId: tasks[0].taskId, visitorIds: ['V1'] });
  });

  it('单店发送未知时仅查到历史邀请不算成功，保留勾选供重试', async () => {
    vi.mocked(inviteVisitors).mockRejectedValueOnce(new Error('timeout'));
    vi.mocked(listInvitations).mockResolvedValue({ data: [{ visitorId: 'V0', status: 'revoked', invitationId: 'old' }] } as any);
    const { wrapper, click } = await open();
    await click('发送邀请');
    const candidates = wrapper.findAll<HTMLInputElement>('section tbody input[type="checkbox"]');
    await candidates[0].setValue(true);
    await click('发送邀请');
    expect(wrapper.text()).toContain('已查到历史邀请：已撤销');
    expect(candidates[0].element.checked).toBe(true);
    expect(wrapper.emitted('changed')).toBeUndefined();
    expect(modal.msgSuccess).not.toHaveBeenCalled();
  });

  it('批量未知后历史已过期邀请不算发送成功，保留门店可重试', async () => {
    vi.mocked(batchInvite).mockRejectedValueOnce(new Error('timeout'));
    vi.mocked(listInvitations).mockResolvedValue({ data: [{ visitorId: 'V0', status: 'expired', invitationId: 'old' }] } as any);
    const { wrapper, click, stores, button } = await open();
    await stores()[0].setValue(true);
    await click('批量派店');
    await wrapper.get('section input[type="radio"]').setValue(true);
    await click('发送邀请');
    await click('核对邀请记录');
    expect(wrapper.text()).toContain('已查到历史邀请：已过期');
    expect(stores()[0].element.checked).toBe(true);
    expect(button('发送邀请').element.disabled).toBe(false);
    expect(wrapper.emitted('changed')).toBeUndefined();
  });

  it('原单店入口仍支持邀请多位访问员，并展示本店历史', async () => {
    const { wrapper, click } = await open();
    vi.mocked(inviteVisitors).mockResolvedValue({ data: [] } as any);
    await click('发送邀请');
    expect(listInvitations).toHaveBeenCalledWith(tasks[0].taskId);
    const candidates = wrapper.findAll('section tbody input[type="checkbox"]');
    await candidates[0].setValue(true);
    await candidates[1].setValue(true);
    await click('发送邀请');
    expect(inviteVisitors).toHaveBeenCalledWith({ taskId: tasks[0].taskId, visitorIds: ['V0', 'V1'] });
    expect(batchInvite).not.toHaveBeenCalled();
  });
});
