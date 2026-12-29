import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import ElementPlus, { ElOption, ElRadioButton, ElSelect, ElTable } from 'element-plus';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import * as Vue from 'vue';
import { getAppeal, listAppeals, listAppealRoundOptions } from '@/api/gs/appeal';
import { listAdmissions, listCandidates, listDispatchRoundOptions, listDispatchTasks, listInvitations, selectInvitation } from '@/api/gs/dispatch';
import { listRound } from '@/api/gs/round';
import type { RoundVO } from '@/api/gs/round/types';
import { approvePrice, getPendingPriceCount, getTask, listTask, rejectPrice } from '@/api/gs/task';
import { getReviewTask, listReviewRoundOptions, listReviewTasks } from '@/api/gs/review';
import Dispatch from '../../dispatch/index.vue';
import Task from '../../task/index.vue';
import Review from '../../review/index.vue';
import Qc from '../../review/qc.vue';
import Appeal from '../../appeal/index.vue';

const { permissions } = vi.hoisted(() => ({ permissions: new Set<string>() }));
vi.mock('@/utils/permission', () => ({ checkPermi: (codes: string[]) => codes.some((code) => permissions.has(code)) }));
vi.mock('@/plugins/auth', () => ({ default: { hasPermiAnd: (codes: string[]) => codes.every((code) => permissions.has(code)) } }));
vi.mock('../tenant', () => ({ isDefaultTenant: () => false }));
vi.mock('@/api/gs/dispatch', () => ({
  listDispatchRoundOptions: vi.fn(), listDispatchTasks: vi.fn(), listCandidates: vi.fn(), listInvitations: vi.fn(), listAdmissions: vi.fn(), selectInvitation: vi.fn()
}));
vi.mock('@/api/gs/review', () => ({
  listReviewRoundOptions: vi.fn(), listReviewTasks: vi.fn(), getReviewTask: vi.fn()
}));
vi.mock('@/api/gs/appeal', () => ({
  listAppealRoundOptions: vi.fn(), listAppeals: vi.fn(), getAppeal: vi.fn()
}));
vi.mock('@/api/gs/report', () => ({}));
vi.mock('@/api/gs/task', () => ({
  listTask: vi.fn(), getPendingPriceCount: vi.fn(), getTask: vi.fn(), approvePrice: vi.fn(), rejectPrice: vi.fn()
}));
vi.mock('@/api/gs/round', () => ({ listRound: vi.fn() }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

const rounds = { rows: [{ roundId: 'R1', roundName: '本品牌轮次' }], total: 1 };
const task = { taskId: 'T1', storeCode: 'A001', storeName: '甲店', status: 'unassigned' };
const wrappers: VueWrapper[] = [];
beforeEach(() => {
  vi.clearAllMocks();
  permissions.clear();
  for (const name of ['computed', 'getCurrentInstance', 'onBeforeUnmount', 'onMounted', 'reactive', 'ref', 'watch'] as const) {
    vi.stubGlobal(name, Vue[name]);
  }
  vi.stubGlobal('useRoute', () => ({ query: {} }));
  vi.mocked(listDispatchRoundOptions).mockResolvedValue(rounds);
  vi.mocked(listDispatchTasks).mockResolvedValue({ rows: [task], total: 1 } as any);
  vi.mocked(listAdmissions).mockResolvedValue({ data: [] } as any);
  vi.mocked(listTask).mockResolvedValue({ rows: [{ ...task, visitorName: '访员甲', status: 'gated' }], total: 1 } as any);
  vi.mocked(listCandidates).mockResolvedValue({ rows: [], total: 0 } as any);
  vi.mocked(listInvitations).mockResolvedValue({ data: [{ invitationId: 'I1', visitorName: '访员', status: 'accepted' }] } as any);
  vi.mocked(listReviewRoundOptions).mockResolvedValue(rounds);
  vi.mocked(listReviewTasks).mockResolvedValue({ rows: [{ ...task, status: 'qc' }], total: 1 } as any);
  vi.mocked(getReviewTask).mockResolvedValue({ data: { task, steps: [], modules: [], questions: [], missing: [], currentStep: null } } as any);
  vi.mocked(listAppealRoundOptions).mockResolvedValue(rounds);
  vi.mocked(listAppeals).mockResolvedValue({ rows: [{ ...task, appealId: 'A1', status: 'pending' }], total: 1 } as any);
});
afterEach(() => {
  wrappers.splice(0).forEach((wrapper) => wrapper.unmount());
  vi.unstubAllGlobals();
});

async function open(page: Vue.Component, ...granted: string[]) {
  granted.forEach((code) => permissions.add(code));
  const wrapper = mount(page, {
    global: {
      plugins: [ElementPlus],
      directives: {
        hasPermi: { mounted: (el, { value }) => { if (!value.some((code: string) => permissions.has(code))) el.remove(); } }
      },
      config: { globalProperties: { parseTime: () => '', animate: { searchAnimate: {} }, $modal: { confirm: vi.fn(), msgSuccess: vi.fn() } } },
      stubs: {
        ElDrawer: { props: { modelValue: Boolean }, template: '<section v-if="modelValue"><slot /></section>' },
        ElDialog: true,
        RightToolbar: true,
        AppealAdjust: true,
        Pagination: true
      }
    }
  });
  wrappers.push(wrapper);
  await flushPromises();
  const changeRound = async (index = 0) => {
    const select = wrapper.findAllComponents(ElSelect)[index];
    select.vm.$emit('update:modelValue', 'R1');
    select.vm.$emit('change', 'R1');
    await flushPromises();
  };
  const click = async (label: string) => {
    await wrapper.findAll('button').find((button) => button.text().trim() === label)!.trigger('click');
    await flushPromises();
  };
  return { wrapper, changeRound, click };
}

describe('最小岗位权限的筛选选项', () => {
  const round = { roundId: '9876543210987654321', roundName: '指定轮次', status: 'running' } as RoundVO;

  it('前台能调价但没有待审批入口，也不请求审批数量', async () => {
    vi.mocked(listRound).mockResolvedValue(rounds as any);
    const { wrapper, click } = await open(Task, 'gs:task:list', 'gs:task:query', 'gs:task:price');
    expect(wrapper.get('tbody').text()).toContain('调价');
    expect(wrapper.text()).not.toContain('待调价审批');
    await click('搜索');
    expect(getPendingPriceCount).not.toHaveBeenCalled();
    expect(vi.mocked(listTask).mock.lastCall![0]).not.toHaveProperty('pendingPriceApproval');
  });

  it.each(['通过', '驳回'])('AM 按轮次筛选待调价审批，在详情%s后清空待办，重置回到普通列表', async (decision) => {
    vi.stubGlobal('ElMessageBox', { prompt: async () => ({ value: '已核对' }) });
    vi.mocked(listRound).mockResolvedValue(rounds as any);
    vi.mocked(getPendingPriceCount).mockResolvedValue({ data: '1' });
    const row = { ...task, roundId: 'R1', auditLogs: [], priceAdjusts: [{ adjustId: 'P1', status: 'pending' }] };
    vi.mocked(getTask).mockResolvedValueOnce({ data: row } as any).mockResolvedValue({ data: { ...row, priceAdjusts: [] } } as any);
    const { wrapper, changeRound, click } = await open(Task, 'gs:task:list', 'gs:task:query', 'gs:task:priceApprove');
    await changeRound();
    await click('搜索');
    expect(getPendingPriceCount).toHaveBeenLastCalledWith(expect.objectContaining({ roundId: 'R1' }));
    await click('待调价审批 1');
    expect(listTask).toHaveBeenLastCalledWith(expect.objectContaining({ roundId: 'R1', pageNum: 1, pendingPriceApproval: true, status: '' }));
    expect(wrapper.get('tbody').text()).toContain('待准入');
    expect(wrapper.text()).not.toContain('驳回');
    await click('详情');
    vi.mocked(listTask).mockResolvedValueOnce({ rows: [], total: 0 } as any);
    await click(decision);
    expect(decision === '通过' ? approvePrice : rejectPrice).toHaveBeenCalledWith('P1', '已核对');
    expect(wrapper.emitted('changed')).toHaveLength(1);
    expect(wrapper.text()).toContain('待调价审批 0');
    expect(wrapper.get('tbody').text()).not.toContain('甲店');
    await click('重置');
    expect(vi.mocked(listTask).mock.lastCall![0]).not.toHaveProperty('pendingPriceApproval');
    expect(wrapper.get('tbody').text()).toContain('甲店');
  });

  it('项目内查看任务锁定指定轮次，重置后仍展示本轮门店、承接人与状态', async () => {
    const { wrapper, click } = await open(() => Vue.h(Task, { round }), 'gs:round:list', 'gs:task:list');
    expect(listRound).not.toHaveBeenCalled();
    expect(listTask).toHaveBeenCalledWith(expect.objectContaining({ roundId: round.roundId }));
    expect(wrapper.findAllComponents(ElSelect)).toHaveLength(1);
    expect(wrapper.text()).toContain('甲店');
    expect(wrapper.text()).toContain('访员甲');
    expect(wrapper.text()).toContain('待准入');
    expect(wrapper.text()).not.toContain('详情');
    await wrapper.get('input[placeholder="请输入门店编码"]').setValue('A01');
    await click('搜索');
    expect(listTask).toHaveBeenLastCalledWith(expect.objectContaining({ roundId: round.roundId, storeCode: 'A01' }));
    await click('重置');
    expect(listTask).toHaveBeenLastCalledWith(expect.objectContaining({ roundId: round.roundId, storeCode: '' }));
  });

  it('项目内直接进入本轮派店和准入，列表权限不能发邀请或确认承接人', async () => {
    const { wrapper, click } = await open(() => Vue.h(Dispatch, { round }), 'gs:dispatch:list');
    expect(listDispatchRoundOptions).not.toHaveBeenCalled();
    expect(listDispatchTasks).toHaveBeenCalledWith(expect.objectContaining({ roundId: round.roundId, stage: 'all' }));
    await wrapper.get('#tab-admission').trigger('click');
    await flushPromises();
    expect(listAdmissions).toHaveBeenCalledWith(round.roundId);
    await wrapper.get('#tab-dispatch').trigger('click');
    await flushPromises();
    await click('邀请记录');
    expect(listInvitations).toHaveBeenCalledWith('T1');
    expect(wrapper.text()).toContain('已接受');
    expect(wrapper.text()).not.toContain('发送邀请');
    expect(wrapper.text()).not.toContain('确认承接人');
  });

  it('待分配列表为空时提示切换全部，有确认权的员工能从本轮邀请看到确认入口', async () => {
    vi.mocked(listDispatchTasks).mockImplementation(async ({ stage }) => stage === 'unassigned' ? { rows: [], total: 0 } : { rows: [{ ...task, dispatchStage: 'awaiting_selection' } as any], total: 1 });
    const { wrapper, click } = await open(() => Vue.h(Dispatch, { round }), 'gs:dispatch:list', 'gs:dispatch:select');
    await click('待分配0');
    expect(listDispatchTasks).toHaveBeenLastCalledWith(expect.objectContaining({ roundId: round.roundId, stage: 'unassigned' }));
    expect(wrapper.text()).toContain('当前阶段没有门店，可切换到「全部」查看');
    await click('全部');
    expect(listDispatchTasks).toHaveBeenLastCalledWith(expect.objectContaining({ roundId: round.roundId, stage: 'all' }));
    await click('邀请记录');
    expect(wrapper.get('section').text()).toContain('确认承接人');
    expect(wrapper.text()).not.toContain('发送邀请');
  });

  it('确认承接人只列已接受者，受限者显示原因并保留撤销', async () => {
    vi.mocked(listInvitations).mockResolvedValueOnce({ data: [
      { invitationId: 'I1', status: 'accepted', visitorName: '受限人', blockedReason: '本轮已承接其他门店' },
      { invitationId: 'I2', status: 'accepted', visitorName: '可确认人' },
      { invitationId: 'I3', status: 'sent', visitorName: '未回复人' }
    ] } as any);
    const initialTask = { ...task, roundId: round.roundId } as any;
    const { wrapper, click } = await open(() => Vue.h(Dispatch, { round, initialTask, mode: 'select' }),
      'gs:dispatch:list', 'gs:dispatch:invite', 'gs:dispatch:select', 'gs:dispatch:revoke');
    expect(listCandidates).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('本轮已承接其他门店');
    expect(wrapper.text()).not.toContain('未回复人');
    const buttons = wrapper.findAll('button').map((b) => b.text());
    expect(buttons.filter((b) => b === '撤销')).toHaveLength(2);
    expect(buttons.filter((b) => b === '确认承接人')).toHaveLength(1);
    await click('全部邀请记录');
    expect(wrapper.text()).toContain('未回复人');
    await click('仅看已接受');
    expect(wrapper.text()).not.toContain('未回复人');
    await wrapper.get('input[type=radio][value=candidates]').setValue(true);
    await flushPromises();
    expect(listCandidates).toHaveBeenCalledWith(expect.objectContaining({ taskId: 'T1' }));
    await wrapper.get('input[type=radio][value=records]').setValue(true);
    await flushPromises();
    await click('确认承接人');
    expect(selectInvitation).toHaveBeenCalledWith('I2');
  });

  it('派店列表岗位可看执行中轮次任务、候选与邀请，保留待分配筛选', async () => {
    const { wrapper, changeRound, click } = await open(Dispatch, 'gs:dispatch:list');
    expect(listDispatchRoundOptions).toHaveBeenCalledWith({ pageNum: 1, pageSize: 30, keyword: '' });
    await changeRound();
    expect(listDispatchTasks).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10, roundId: 'R1', stage: 'all' });
    await click('待分配0');
    expect(listDispatchTasks).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 10, roundId: 'R1', stage: 'unassigned' });
    await click('全部');
    expect(listDispatchTasks).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 10, roundId: 'R1', stage: 'all' });
    await click('邀请记录');
    expect(listCandidates).toHaveBeenCalledWith(expect.objectContaining({ taskId: 'T1' }));
    expect(listInvitations).toHaveBeenCalledWith('T1');
    const actions = wrapper.findAll('button').map((button) => button.text().trim());
    for (const label of ['发送邀请', '确认承接人', '撤销', '标记通过']) expect(actions).not.toContain(label);
  });

  it.each([['审核工作台', Review], ['QC 放行', Qc]] as const)('%s 的仅列表岗位可选轮次，点击行不查详情', async (_label, page) => {
    const { wrapper, changeRound } = await open(page, 'gs:review:list');
    expect(listReviewRoundOptions).toHaveBeenCalledWith({ pageNum: 1, pageSize: 30, keyword: '' });
    await changeRound();
    wrapper.getComponent(ElTable).vm.$emit('row-click', { ...task, status: 'qc' });
    await flushPromises();
    expect(getReviewTask).not.toHaveBeenCalled();
    expect(wrapper.text()).not.toContain('批量放行未抽中');
    expect(wrapper.text()).not.toContain('查看放行');
  });

  it('没有评分权限时不显示退回筛选，打开待办链接仍查询普通列表', async () => {
    vi.stubGlobal('useRoute', () => ({ query: { pendingReturn: '1' } }));
    vi.mocked(listReviewTasks).mockResolvedValue({ rows: [{ ...task, status: 'scoring', ckReadOnly: true }], total: 1 } as any);
    const { wrapper, click } = await open(Review, 'gs:review:list', 'gs:review:query');
    expect(wrapper.findAllComponents(ElRadioButton).some((opt) => opt.props('value') === 'pendingReturn')).toBe(false);
    expect(vi.mocked(listReviewTasks).mock.lastCall![0].pendingReturn).toBeUndefined();
    expect(vi.mocked(listReviewTasks).mock.lastCall![0].status).toBe('');
    expect(listReviewTasks).toHaveBeenCalledOnce();
    await click('查看');
    expect(getReviewTask).toHaveBeenCalledWith('T1');
  });

  it('在审核工作台筛选退回待办并展示退回来源、原因和访问员提交次数', async () => {
    vi.stubGlobal('useRoute', () => ({ query: { pendingReturn: '1' } }));
    vi.mocked(listReviewTasks).mockResolvedValue({ rows: [{ ...task, status: 'scoring', submitCount: 1,
      pendingReturn: { fromStepName: 'QC 终审', reason: '请核对第 3 题录音' } }], total: 1 } as any);
    const { wrapper, changeRound, click } = await open(Review, 'gs:review:list', 'gs:review:judge', 'gs:review:query');
    expect(listReviewTasks).toHaveBeenLastCalledWith(expect.objectContaining({ pendingReturn: true, pageNum: 1 }));
    expect(vi.mocked(listReviewTasks).mock.lastCall![0]).not.toHaveProperty('status');
    expect(wrapper.findAllComponents(ElRadioButton).find((opt) => opt.props('value') === 'pendingReturn')?.text()).toBe('退回待处理');
    expect(wrapper.text()).toContain('QC 终审');
    expect(wrapper.text()).toContain('请核对第 3 题录音');
    expect(wrapper.text()).toContain('访问员最近提交');
    expect(wrapper.get('tbody').text()).toContain('第 1 次提交');
    await click('重置');
    expect(vi.mocked(listReviewTasks).mock.lastCall![0].pendingReturn).toBeUndefined();
    await changeRound();
    await wrapper.get('input[type=radio][value=pendingReturn]').setValue(true);
    await flushPromises();
    expect(listReviewTasks).toHaveBeenLastCalledWith(expect.objectContaining({ pendingReturn: true, pageNum: 1 }));
  });

  it('同品牌 CK 可接手 QC 退回和其他 CK 退回后补正的答卷，普通初审仍显示评分中', async () => {
    const row = { ...task, status: 'scoring', currentStep: 'ck', currentStepName: 'CK 评分' };
    vi.mocked(listReviewTasks).mockResolvedValue({ rows: [
      { ...row, pendingReturn: { reason: '请核实录音' } },
      { ...row, taskId: 'T3', status: 'rescoring', storeCode: 'QIMU06', storeName: '栖木咖啡·黄浦店',
        pendingReturn: { visitorCorrection: true, operatorName: '另一位评分员', reason: '请补拍门头照片' } },
      { ...row, taskId: 'T4', storeCode: 'QIMU07' }
    ], total: 3 } as any);
    const { wrapper } = await open(Review, 'gs:review:list', 'gs:review:judge', 'gs:review:query');
    const returned = wrapper.findAll('tbody tr').find((row) => row.text().includes('请核实录音'))!;
    expect(returned.text()).toContain('退回待处理');
    expect(returned.get('button').text()).toBe('审核');
    const corrected = wrapper.findAll('tbody tr').find((row) => row.text().includes('QIMU06'))!;
    expect(corrected.text()).toContain('栖木咖啡·黄浦店');
    expect(corrected.text()).toContain('待重评');
    expect(corrected.text()).toContain('请补拍门头照片');
    expect(corrected.get('button').text()).toBe('审核');
    expect(wrapper.findAll('tbody tr').find((row) => row.text().includes('QIMU07'))!.text()).toContain('评分中');
    await corrected.get('button').trigger('click');
    await flushPromises();
    expect(getReviewTask).toHaveBeenCalledWith('T3');
  });

  it.each([['审核工作台', Review, listReviewTasks], ['单店任务', Task, listTask]] as const)(
    '%s 未收到共享提醒时也按任务状态展示和筛选待重评', async (_name, page, list) => {
      vi.mocked(listRound).mockResolvedValue({ rows: [round], total: 1 } as any);
      vi.mocked(list).mockResolvedValue({ rows: [{ ...task, status: 'rescoring' }], total: 1 } as any);
      const { wrapper, click } = await open(page, 'gs:task:list', 'gs:review:list');
      expect(wrapper.get('tbody').text()).toContain('待重评');
      if (page === Review) {
        await wrapper.get('input[type=radio][value=rescoring]').setValue(true);
        await flushPromises();
      } else {
        const status = wrapper.findAllComponents(ElSelect).find((select) =>
          select.findAllComponents(ElOption).some((opt) => opt.props('value') === 'rescoring' && opt.props('label') === '待重评')
        )!;
        status.vm.$emit('update:modelValue', 'rescoring');
        await click('搜索');
      }
      expect(list).toHaveBeenLastCalledWith(expect.objectContaining({ pageNum: 1, status: 'rescoring' }));
      expect(vi.mocked(list).mock.lastCall![0]).not.toHaveProperty('pendingReturn');
    }
  );

  it('有审核查询权的 QC 岗位点击行可以打开详情', async () => {
    const { wrapper, changeRound } = await open(Qc, 'gs:review:list', 'gs:review:query', 'gs:review:release');
    await changeRound();
    wrapper.getComponent(ElTable).vm.$emit('row-click', { ...task, status: 'qc' });
    await flushPromises();
    expect(getReviewTask).toHaveBeenCalledWith('T1');
    expect(wrapper.text()).toContain('批量放行未抽中');
  });

  it('申诉页以本岗位可见轮次筛查工单，只有列表权限时不查详情', async () => {
    const { wrapper, changeRound, click } = await open(Appeal, 'gs:appeal:list');
    expect(listAppealRoundOptions).toHaveBeenCalledWith({ pageNum: 1, pageSize: 30, keyword: '' });
    await changeRound(1);
    await click('搜索');
    expect(listAppeals).toHaveBeenLastCalledWith(expect.objectContaining({ roundId: 'R1' }));
    wrapper.getComponent(ElTable).vm.$emit('row-click', { appealId: 'A1' });
    await flushPromises();
    expect(getAppeal).not.toHaveBeenCalled();
  });
});
