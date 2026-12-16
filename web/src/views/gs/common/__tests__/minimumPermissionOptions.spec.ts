import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import ElementPlus, { ElRadioGroup, ElSelect, ElTable } from 'element-plus';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import * as Vue from 'vue';
import { getAppeal, listAppeals, listAppealRoundOptions } from '@/api/gs/appeal';
import { listCandidates, listDispatchRoundOptions, listDispatchTasks, listInvitations } from '@/api/gs/dispatch';
import { getReviewTask, listReviewRoundOptions, listReviewTasks } from '@/api/gs/review';
import Dispatch from '../../dispatch/index.vue';
import Review from '../../review/index.vue';
import Qc from '../../review/qc.vue';
import Appeal from '../../appeal/index.vue';

const { permissions } = vi.hoisted(() => ({ permissions: new Set<string>() }));
vi.mock('@/utils/permission', () => ({ checkPermi: (codes: string[]) => codes.some((code) => permissions.has(code)) }));
vi.mock('../tenant', () => ({ isDefaultTenant: () => false }));
vi.mock('@/api/gs/dispatch', () => ({
  listDispatchRoundOptions: vi.fn(), listDispatchTasks: vi.fn(), listCandidates: vi.fn(), listInvitations: vi.fn()
}));
vi.mock('@/api/gs/review', () => ({
  listReviewRoundOptions: vi.fn(), listReviewTasks: vi.fn(), getReviewTask: vi.fn()
}));
vi.mock('@/api/gs/appeal', () => ({
  listAppealRoundOptions: vi.fn(), listAppeals: vi.fn(), getAppeal: vi.fn()
}));
vi.mock('@/api/gs/report', () => ({}));
vi.mock('@/api/gs/task', () => ({}));
vi.mock('@/api/gs/round', () => ({}));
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
      config: { globalProperties: { parseTime: () => '' } },
      stubs: {
        ElDrawer: { props: { modelValue: Boolean }, template: '<section v-if="modelValue"><slot /></section>' },
        ElDialog: true,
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
  it('派店列表岗位可看执行中轮次任务、候选与邀请，保留待分配筛选', async () => {
    const { wrapper, changeRound, click } = await open(Dispatch, 'gs:dispatch:list');
    expect(listDispatchRoundOptions).toHaveBeenCalledWith({ pageNum: 1, pageSize: 30, keyword: '' });
    await changeRound();
    expect(listDispatchTasks).toHaveBeenCalledWith({ pageNum: 1, pageSize: 10, roundId: 'R1', onlyUnassigned: true });
    const filter = wrapper.getComponent(ElRadioGroup);
    filter.vm.$emit('update:modelValue', false);
    filter.vm.$emit('change', false);
    await flushPromises();
    expect(listDispatchTasks).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 10, roundId: 'R1', onlyUnassigned: false });
    await click('派店');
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
