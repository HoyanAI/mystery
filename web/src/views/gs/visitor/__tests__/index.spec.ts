import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus, { ElMessageBox } from 'element-plus';
import { changeVisitorStatus, listVisitor } from '@/api/gs/visitor';
import Visitor from '../index.vue';

vi.mock('@/api/gs/visitor', () => ({
  listVisitor: vi.fn(),
  changeVisitorStatus: vi.fn(),
  getVisitor: vi.fn(),
  approveVisitor: vi.fn(),
  rejectVisitor: vi.fn()
}));
vi.mock('@/api/gs/blacklist', () => ({ addBlacklist: vi.fn() }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  for (const name of ['getCurrentInstance', 'ref', 'reactive', 'toRefs', 'onMounted'] as const) vi.stubGlobal(name, Vue[name]);
});
afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

const visitor = { visitorId: '7', realName: '小王', authStatus: 'verified', status: '0' };
const applied = {
  confirmationRequired: false,
  returnedTaskCount: 0,
  remainingTaskCount: 0,
  remainingInvitationCount: 0,
  cleanupCheckFailed: false
};
const confirmRequired = { ...applied, confirmationRequired: true, returnedTaskCount: '2' };

async function openPage() {
  const modal = { confirm: vi.fn().mockResolvedValue('confirm'), msgSuccess: vi.fn(), msgWarning: vi.fn() };
  vi.mocked(listVisitor).mockResolvedValue({ rows: [visitor], total: 1 } as any);
  const wrapper = mount(Visitor, {
    global: {
      plugins: [ElementPlus],
      directives: { hasPermi: () => {} },
      config: { globalProperties: { animate: { searchAnimate: {} }, parseTime: () => '', $modal: modal } },
      stubs: { RightToolbar: true, Pagination: true, ElDialog: true, ElDrawer: true }
    }
  });
  await flushPromises();
  return {
    modal,
    click: async (label: string) => {
      const button = wrapper.findAll('button').find((element) => element.text() === label);
      expect(button).toBeDefined();
      await button!.trigger('click');
      await flushPromises();
    }
  };
}

describe('停用访问员', () => {
  it('显示跨品牌待补正数，取消后不提交确认', async () => {
    vi.mocked(changeVisitorStatus).mockResolvedValue({ data: confirmRequired } as any);
    const confirm = vi.spyOn(ElMessageBox, 'confirm').mockRejectedValue('cancel');
    const { click, modal } = await openPage();

    await click('停用');

    expect(confirm).toHaveBeenCalledWith(expect.stringContaining('2 个任务等待补正'), '收回待补正任务', expect.anything());
    expect(changeVisitorStatus).toHaveBeenCalledExactlyOnceWith('7', '1');
    expect(modal.msgSuccess).not.toHaveBeenCalled();
  });

  it('明确确认后发送停用请求，部分失败显示重试且不提示全部成功', async () => {
    vi.spyOn(ElMessageBox, 'confirm').mockResolvedValue('confirm');
    vi.mocked(changeVisitorStatus)
      .mockResolvedValueOnce({ data: confirmRequired } as any)
      .mockResolvedValueOnce({ data: { ...applied, remainingTaskCount: 1 } } as any)
      .mockResolvedValueOnce({ data: applied } as any);
    const { click, modal } = await openPage();
    vi.mocked(listVisitor).mockResolvedValue({ rows: [{ ...visitor, status: '1' }], total: 1 } as any);

    await click('停用');

    expect(changeVisitorStatus).toHaveBeenNthCalledWith(2, '7', '1', true);
    expect(modal.msgWarning).toHaveBeenCalledWith(expect.stringContaining('还有 1 项任务'));
    expect(modal.msgSuccess).not.toHaveBeenCalled();

    await click('重试收回');

    expect(modal.msgSuccess).toHaveBeenCalledExactlyOnceWith('收回完成');
  });
});
