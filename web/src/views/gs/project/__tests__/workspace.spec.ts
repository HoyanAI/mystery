import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import { reactive } from 'vue';
import ElementPlus from 'element-plus';
import { getProject, listProject } from '@/api/gs/project';
import { listRound, listRoundStores } from '@/api/gs/round';
import { listQuestionnaire } from '@/api/gs/questionnaire';
import { getPendingPriceCount, getTaskStatusCounts, listTask } from '@/api/gs/task';
import { markAdmission } from '@/api/gs/dispatch';
import modal from '@/plugins/modal';
import { checkPermi } from '@/utils/permission';
import Workspace from '../ProjectWorkspace.vue';
import Rounds from '../../round/index.vue';

const { routeState, push, replace, openCreate, openRoster, identity, dynamicTenant } = vi.hoisted(() => ({
  routeState: { path: '/gs/project', query: {} as Record<string, string | undefined> },
  push: vi.fn(),
  replace: vi.fn(),
  openCreate: vi.fn(),
  openRoster: vi.fn(),
  identity: { userId: 'user1', tenantId: 'tenant1' },
  dynamicTenant: { tenantId: '' }
}));

vi.mock('vue-router', () => ({
  useRoute: () => route,
  useRouter: () => ({ push, replace }),
  onBeforeRouteLeave: vi.fn(),
  onBeforeRouteUpdate: vi.fn()
}));
vi.mock('@/api/gs/project', () => ({ getProject: vi.fn(), listProject: vi.fn() }));
vi.mock('@/api/gs/round', () => ({ listRound: vi.fn(), listRoundStores: vi.fn() }));
vi.mock('@/api/gs/questionnaire', () => ({ listQuestionnaire: vi.fn() }));
vi.mock('@/api/gs/task', () => ({ getPendingPriceCount: vi.fn(), getTaskStatusCounts: vi.fn(), listTask: vi.fn() }));
vi.mock('@/api/gs/dispatch', () => ({ markAdmission: vi.fn() }));
vi.mock('@/plugins/modal', () => ({ default: { confirm: vi.fn(), msgSuccess: vi.fn() } }));
vi.mock('../../dispatch/index.vue', () => ({
  __esModule: true,
  default: { props: ['mode', 'initialTask'], template: '<div class="dispatch-mode">{{ mode }}-{{ initialTask.taskId }}</div>' }
}));
vi.mock('../../task/index.vue', () => ({
  __esModule: true,
  default: {
    props: ['initialDetail', 'round'],
    emits: ['changed'],
    template: `<button class="approve" @click="$emit('changed')">通过 {{ initialDetail?.storeName }}</button>`
  }
}));
vi.mock('@/utils/permission', () => ({ checkPermi: vi.fn() }));
vi.mock('@/store/modules/user', () => ({ useUserStore: () => identity }));
vi.mock('@/store/modules/dynamicTenant', () => ({ useDynamicTenantStore: () => dynamicTenant }));
vi.mock('../../exam/ProjectPapers.vue', () => ({
  __esModule: true,
  default: { props: ['project'], template: '<div>考试-{{ project.projectId }}</div>', methods: { confirmLeave: async () => true } }
}));
vi.mock('../../questionnaire/index.vue', () => ({
  __esModule: true,
  default: { props: ['project'], template: '<div>问卷-{{ project.projectId }}</div>' }
}));
vi.mock('../../round/index.vue', () => ({
  default: {
    props: ['project', 'embeddedActionsOnly'],
    template: '<div>轮次-{{ project.projectId }}</div>',
    methods: { openCreate, openRoster }
  }
}));

const project = { projectId: '9123456789012345678', projectName: '甲项目', status: '0' };
const projectId = project.projectId;
const route = reactive(routeState);
const papers = [
  { projectId, questionnaireId: 'paper-empty', questionnaireName: '还未创建轮次' },
  { projectId, questionnaireId: 'paper-one', questionnaireName: '服务巡检' },
  { projectId, questionnaireId: 'paper-two', questionnaireName: '门店复查' }
];
const rounds = [
  { projectId, questionnaireId: 'paper-one', roundId: 'older', roundName: '十一月轮次', startDate: '2026-11-01', status: 'draft', storeCount: 2 },
  { projectId, questionnaireId: 'paper-one', roundId: 'newer', roundName: '十二月轮次', startDate: '2026-12-01', status: 'running', storeCount: 6 },
  {
    projectId,
    questionnaireId: 'paper-one',
    roundId: 'same-date',
    roundName: '同日后列轮次',
    startDate: '2026-12-01',
    status: 'finished',
    storeCount: 3
  },
  { projectId, questionnaireId: 'paper-two', roundId: 'repeat', roundName: '复查轮次', startDate: '2026-12-22', status: 'draft', storeCount: 1 }
];
const permissions = [
  'gs:project:query',
  'gs:questionnaire:list',
  'gs:questionnaire:query',
  'gs:round:list',
  'gs:round:add',
  'gs:round:query',
  'gs:task:list'
];

enableAutoUnmount(afterEach);
afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});
beforeEach(() => {
  vi.resetAllMocks();
  sessionStorage.clear();
  identity.userId = 'user1';
  identity.tenantId = 'tenant1';
  dynamicTenant.tenantId = '';
  route.query = { projectId };
  push.mockImplementation((location) => {
    route.query = location.query;
  });
  replace.mockImplementation((location) => {
    route.query = location.query;
  });
  vi.mocked(getProject).mockResolvedValue({ data: project } as any);
  vi.mocked(listQuestionnaire).mockResolvedValue({ rows: papers, total: papers.length } as any);
  vi.mocked(listRound).mockResolvedValue({ rows: rounds, total: rounds.length } as any);
  vi.mocked(listRoundStores).mockResolvedValue({ data: [{ id: 'entry', storeName: '待测门店甲', basePrice: '200.00' }] } as any);
  vi.mocked(getPendingPriceCount).mockResolvedValue({ data: 0 });
  vi.mocked(getTaskStatusCounts).mockImplementation(async (_, roundId) => ({
    data: roundId ? { unassigned: 1, gated: 1, returned: 1, scoring: 1, released: 1, cancelled: 1 } : { released: 3, ready: 3, cancelled: 1 }
  }));
  vi.mocked(listTask).mockResolvedValue({
    rows: [{ taskId: 't1', roundId: 'newer', storeName: '待派门店乙', status: 'unassigned', visitorName: '未确认邀请人' }],
    total: 1
  } as any);
});

async function open(allowed = permissions) {
  vi.mocked(checkPermi).mockImplementation((codes: string[]) => codes.some((code) => allowed.includes(code)));
  const wrapper = mount(Workspace, { props: { projectId }, global: { plugins: [ElementPlus], stubs: ['pagination'] } });
  await flushPromises();
  return wrapper;
}

describe('项目轮次导航与轮次详情', () => {
  it('汇总跨页可见项目数据，并优先执行中的轮次', async () => {
    vi.mocked(listRound)
      .mockResolvedValueOnce({ rows: [rounds[0]], total: 101 } as any)
      .mockResolvedValueOnce({ rows: [...rounds.slice(1), { ...rounds[3], projectId: '2', roundId: 'foreign' }], total: 101 } as any);
    const wrapper = await open();
    expect(getProject).toHaveBeenCalledWith(projectId);
    expect(listRound).toHaveBeenCalledTimes(2);
    expect(listRound).toHaveBeenLastCalledWith({ pageNum: 2, pageSize: 100, projectId });
    expect(wrapper.get('.round-heading').text()).toContain('十二月轮次');
    expect(wrapper.get('.round-node[aria-pressed="true"]').text()).toContain('十二月轮次');
    const header = wrapper.get('.page-header');
    expect(header.findAll('.project-summary strong').map((value) => value.text())).toEqual(['3 份', '4 轮', '1 轮', '3 / 7']);
    expect(header.get('.project-progress').text()).toContain('已放行 3 / 7');
    expect(wrapper.find('.round-list-heading [aria-label="创建审查轮次"]').exists()).toBe(true);
    expect(wrapper.findAll('.round-node')).toHaveLength(4);
    expect(wrapper.text()).toContain('待派门店乙');
    expect(wrapper.text()).not.toContain('未确认邀请人');
    const executing = wrapper.findAll('.task-filters button').find((button) => button.text().startsWith('执行中'))!;
    expect(executing.text()).toContain('执行中 1');
    expect(wrapper.get('.task-filters').text()).toContain('待准入 1');
    expect(wrapper.get('.task-filters').text()).not.toContain('待前台确认');
    expect(wrapper.get('.task-filters').text()).not.toContain('待调价审批');
    expect(getPendingPriceCount).not.toHaveBeenCalled();
    expect(getTaskStatusCounts).toHaveBeenCalledWith(projectId, 'newer');
    await executing.trigger('click');
    expect(listTask).toHaveBeenLastCalledWith(expect.objectContaining({ projectId, roundId: 'newer', statuses: 'ready,doing,returned' }));
    expect(vi.mocked(listTask).mock.lastCall?.[0]).not.toHaveProperty('dispatchProgress');
  });

  it('AM 筛选本轮待调价审批，保留任务进度，详情审批后只刷新一次并保留筛选', async () => {
    vi.mocked(getPendingPriceCount).mockResolvedValueOnce({ data: '1' });
    const wrapper = await open([...permissions, 'gs:task:priceApprove', 'gs:task:query']);
    expect(getPendingPriceCount).toHaveBeenCalledWith({ projectId, roundId: 'newer' });
    const filters = wrapper.get('.task-filters');
    expect(filters.text()).toContain('全部 6');
    const pending = filters.findAll('button').find((button) => button.text() === '待调价审批 1')!;
    await filters
      .findAll('button')
      .find((button) => button.text().startsWith('待准入'))!
      .trigger('click');
    await pending.trigger('click');
    await flushPromises();
    expect(pending.attributes('aria-pressed')).toBe('true');
    expect(listTask).toHaveBeenLastCalledWith(
      expect.objectContaining({
        projectId,
        roundId: 'newer',
        pageNum: 1,
        statuses: undefined,
        pendingPriceApproval: true
      })
    );
    expect(wrapper.get('.detail-scroll').text()).toContain('待分配');
    await wrapper.get('.task-row-actions button').trigger('click');
    await flushPromises();
    expect(wrapper.get('.approve').text()).toContain('待派门店乙');
    vi.mocked(listTask)
      .mockClear()
      .mockResolvedValue({ rows: [], total: 0 } as any);
    await wrapper.get('.approve').trigger('click');
    await flushPromises();
    expect(listTask).toHaveBeenCalledTimes(1);
    expect(listTask).toHaveBeenCalledWith(expect.objectContaining({ pendingPriceApproval: true }));
    expect(getPendingPriceCount).toHaveBeenCalledTimes(2);
    expect(pending.text()).toBe('待调价审批 0');
    expect(wrapper.text()).toContain('本轮暂无待审批的调价申请');
    await filters
      .findAll('button')
      .find((button) => button.text().startsWith('全部'))!
      .trigger('click');
    expect(vi.mocked(listTask).mock.lastCall?.[0]).not.toHaveProperty('pendingPriceApproval');
  });

  it('切换轮次清除调价筛选，忽略旧轮次迟到的待审批数', async () => {
    let finishCount!: (result: { data: number }) => void;
    vi.mocked(getPendingPriceCount).mockReturnValueOnce(
      new Promise((resolve) => {
        finishCount = resolve;
      })
    );
    const wrapper = await open([...permissions, 'gs:task:priceApprove']);
    await wrapper
      .findAll('.task-filters button')
      .find((button) => button.text().startsWith('待调价审批'))!
      .trigger('click');
    route.query = { projectId, roundId: 'same-date' };
    await flushPromises();
    finishCount({ data: 8 });
    await flushPromises();
    expect(getPendingPriceCount).toHaveBeenLastCalledWith({ projectId, roundId: 'same-date' });
    expect(wrapper.get('.task-filters').text()).toContain('待调价审批 0');
    expect(wrapper.get('.task-filters [aria-pressed="true"]').text()).toContain('全部');
    expect(vi.mocked(listTask).mock.lastCall?.[0]).not.toHaveProperty('pendingPriceApproval');
  });

  it('调价统计失败时保留正常任务数量，允许 AM 刷新重试', async () => {
    vi.mocked(getPendingPriceCount).mockRejectedValueOnce(new Error('加载失败'));
    const wrapper = await open([...permissions, 'gs:task:priceApprove']);
    expect(wrapper.get('.task-filters').text()).toContain('全部 6');
    expect(wrapper.get('.task-filters').text()).toContain('待调价审批 —');
    expect(wrapper.text()).toContain('轮次明细加载失败');
    await wrapper.get('button[aria-label="刷新"]').trigger('click');
    await flushPromises();
    expect(wrapper.get('.task-filters').text()).toContain('待调价审批 0');
    expect(wrapper.text()).not.toContain('轮次明细加载失败');
  });

  it.each([true, false])('评分中、待重评和待 QC 分别计数、独立筛选（有派店权限：%s）', async (canDispatch) => {
    vi.mocked(getTaskStatusCounts).mockResolvedValue({ data: { scoring: 2, rescoring: 4, qc: 1, released: 3 } });
    const wrapper = await open(canDispatch ? [...permissions, 'gs:dispatch:list'] : permissions);
    const filters = wrapper.get('.task-filters');
    expect(filters.text()).not.toContain('审核中');
    expect(filters.text()).toContain('全部 10');
    for (const [label, status] of [
      ['评分中 2', 'scoring'],
      ['待重评 4', 'rescoring'],
      ['待 QC 1', 'qc']
    ]) {
      const button = filters.findAll('button').find((item) => item.text() === label)!;
      await button.trigger('click');
      await flushPromises();
      expect(button.attributes('aria-pressed')).toBe('true');
      expect(listTask).toHaveBeenLastCalledWith(expect.objectContaining({ projectId, roundId: 'newer', statuses: status, pageNum: 1 }));
    }
  });

  it('按店展示派店进度，选择承接人直达已接受名单，轮次统计与筛选使用同一口径', async () => {
    vi.mocked(getTaskStatusCounts).mockResolvedValue({ data: { awaiting_reply: 2, awaiting_selection: 1, gated: 1, ready: 1 } });
    vi.mocked(listTask).mockResolvedValue({
      rows: [
        { roundId: 'newer', taskId: 'T1', status: 'unassigned', dispatchStage: 'awaiting_selection', acceptedInviteCount: 2, pendingInviteCount: 1 }
      ],
      total: 1
    } as any);
    const wrapper = await open([...permissions, 'gs:dispatch:list', 'gs:dispatch:select', 'gs:dispatch:invite']);
    expect(getTaskStatusCounts).toHaveBeenCalledWith(projectId);
    expect(getTaskStatusCounts).toHaveBeenCalledWith(projectId, 'newer', true);
    expect(wrapper.get('.task-filters').text()).toContain('全部 5');
    expect(wrapper.get('.task-filters').text()).toContain('待访问员回复 2');
    await wrapper
      .findAll('.task-filters button')
      .find((b) => b.text() === '待前台确认 1')!
      .trigger('click');
    await flushPromises();
    expect(listTask).toHaveBeenLastCalledWith(expect.objectContaining({ statuses: 'awaiting_selection', dispatchProgress: true }));
    expect(wrapper.text()).toContain('2 人已接受，1 人待回复');
    await wrapper
      .findAll('.task-row-actions button')
      .find((b) => b.text() === '确认承接人')!
      .trigger('click');
    await flushPromises();
    expect(wrapper.get('.dispatch-mode').text()).toBe('select-T1');
    await wrapper
      .findAll('.task-row-actions button')
      .find((b) => b.text() === '邀请记录')!
      .trigger('click');
    await flushPromises();
    expect(wrapper.get('.dispatch-mode').text()).toBe('history-T1');
  });

  it('只有可手工准入的门店显示操作，准入后刷新当前筛选', async () => {
    const task = { roundId: 'newer', status: 'gated', visitorId: 'V1', visitorName: '小李', storeName: '甲店' };
    vi.mocked(listTask).mockResolvedValue({
      rows: [
        { ...task, taskId: 'T1', canAdmit: true },
        { ...task, taskId: 'T2', visitorId: 'V2', canAdmit: false, gateReason: '待实名认证' }
      ],
      total: 2
    } as any);
    const wrapper = await open([...permissions, 'gs:dispatch:list', 'gs:dispatch:admission']);
    await wrapper
      .findAll('.task-filters button')
      .find((b) => b.text().startsWith('待准入'))!
      .trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('待实名认证');
    const buttons = wrapper.findAll('.task-row-actions button').filter((b) => b.text() === '准入');
    expect(buttons).toHaveLength(1);
    vi.mocked(modal.confirm).mockRejectedValueOnce('cancel');
    await buttons[0].trigger('click');
    await flushPromises();
    expect(markAdmission).not.toHaveBeenCalled();
    await buttons[0].trigger('click');
    await flushPromises();
    expect(modal.confirm).toHaveBeenCalledWith(expect.stringMatching(/甲店.*小李.*培训考试.*实名认证/));
    expect(markAdmission).toHaveBeenCalledWith({ roundId: 'newer', visitorId: 'V1' });
    expect(listTask).toHaveBeenCalledTimes(3);
    expect(listTask).toHaveBeenLastCalledWith(expect.objectContaining({ statuses: 'gated' }));
    expect(getTaskStatusCounts).toHaveBeenCalledTimes(3);
  });

  it('可见时每 30 秒刷新，恢复焦点立即更新，保留当前筛选和已打开的抽屉', async () => {
    vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] });
    const hidden = vi.spyOn(document, 'hidden', 'get').mockReturnValue(false);
    const wrapper = await open([...permissions, 'gs:dispatch:list']);
    await wrapper
      .findAll('.task-filters button')
      .find((b) => b.text().startsWith('待分配'))!
      .trigger('click');
    await flushPromises();
    await wrapper.get('.task-row-actions button').trigger('click');
    await flushPromises();
    vi.mocked(listTask).mockClear();
    vi.advanceTimersByTime(30000);
    await flushPromises();
    expect(listTask).toHaveBeenCalledTimes(1);
    hidden.mockReturnValue(true);
    vi.advanceTimersByTime(30000);
    expect(listTask).toHaveBeenCalledTimes(1);
    hidden.mockReturnValue(false);
    window.dispatchEvent(new Event('focus'));
    await flushPromises();
    expect(listTask).toHaveBeenCalledTimes(2);
    expect(listTask).toHaveBeenLastCalledWith(expect.objectContaining({ statuses: 'unassigned' }));
    expect(wrapper.get('.dispatch-mode').text()).toBe('history-t1');
    expect(listRound).toHaveBeenCalledTimes(1);
  });

  it('直接切换草稿轮次，清空任务筛选，只查名单并进入共用抽屉', async () => {
    const wrapper = await open();
    await wrapper
      .findAll('.task-filters button')
      .find((button) => button.text().startsWith('待准入'))!
      .trigger('click');
    await wrapper
      .findAll('.round-node')
      .find((button) => button.text().includes('复查轮次'))!
      .trigger('click');
    await flushPromises();
    expect(wrapper.find('.task-filters').exists()).toBe(false);
    expect(listRoundStores).toHaveBeenCalledWith('repeat');
    expect(wrapper.text()).toContain('待测门店甲');
    expect(wrapper.text()).not.toContain('待派门店乙');
    const roster = wrapper.findAll('.round-actions button').find((button) => button.text() === '配置门店')!;
    await roster.trigger('click');
    expect(openRoster).toHaveBeenCalledWith(expect.objectContaining({ roundId: 'repeat', projectId }));
  });

  it('管理问卷保留选中轮次，原样恢复到项目路由', async () => {
    route.query = { projectId, roundId: 'newer', questionnaireId: 'paper-one' };
    const wrapper = await open();
    await wrapper
      .findAll('.project-tabs button')
      .find((button) => button.text().startsWith('项目问卷'))!
      .trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('问卷-' + projectId);
    expect(push).toHaveBeenCalledWith({
      path: '/gs/project',
      query: { projectId, roundId: 'newer', questionnaireId: 'paper-one', tab: 'questionnaires' }
    });
    await wrapper
      .findAll('.project-tabs button')
      .find((button) => button.text() === '轮次与任务')!
      .trigger('click');
    await flushPromises();
    expect(wrapper.get('.round-heading').text()).toContain('十二月轮次');
  });

  it('显式轮次优先，会话记忆最近选择，按当前用户和动态租户隔离', async () => {
    const wrapper = await open();
    await wrapper
      .findAll('.round-node')
      .find((button) => button.text().includes('复查轮次'))!
      .trigger('click');
    await flushPromises();
    expect(wrapper.get('.round-heading').text()).toContain('复查轮次');
    wrapper.unmount();
    route.query = { projectId };
    const remembered = await open();
    expect(remembered.get('.round-heading').text()).toContain('复查轮次');
    remembered.unmount();
    route.query = { projectId, roundId: 'same-date', questionnaireId: 'paper-one' };
    const explicit = await open();
    expect(explicit.get('.round-heading').text()).toContain('同日后列轮次');
    explicit.unmount();
    route.query = { projectId };
    identity.userId = 'user2';
    const otherUser = await open();
    expect(otherUser.get('.round-heading').text()).toContain('十二月轮次');
    otherUser.unmount();
    identity.userId = 'user1';
    dynamicTenant.tenantId = 'tenant2';
    const otherTenant = await open();
    expect(otherTenant.get('.round-heading').text()).toContain('十二月轮次');
  });

  it('兼容仅带问卷的旧链接，找不到该问卷轮次时给出明确提示', async () => {
    route.query = { projectId, questionnaireId: 'paper-two' };
    const wrapper = await open();
    expect(wrapper.get('.round-heading').text()).toContain('复查轮次');
    route.query = { projectId, questionnaireId: 'paper-empty' };
    await flushPromises();
    expect(wrapper.get('.detail-empty').text()).toContain('此问卷暂无审查轮次');
  });

  it('从当前轮次创建时带入对应问卷', async () => {
    const wrapper = await open();
    await wrapper
      .findAll('.round-node')
      .find((button) => button.text().includes('复查轮次'))!
      .trigger('click');
    await flushPromises();
    await wrapper.get('.round-list-heading [aria-label="创建审查轮次"]').trigger('click');
    expect(openCreate).toHaveBeenCalledWith('paper-two');
  });

  it('新建同名轮次后按返回的编号选中，名单由轮次组件打开一次', async () => {
    const wrapper = await open();
    const actions = wrapper.getComponent(Rounds);
    const created = { ...rounds[3], roundId: '9123456789012345679', storeCount: 0 };
    actions.vm.$emit('created', { ...created, projectId: 'other' });
    expect(push).not.toHaveBeenCalled();
    vi.mocked(listRound).mockResolvedValueOnce({ rows: [...rounds, created], total: rounds.length + 1 } as any);
    actions.vm.$emit('created', created);
    actions.vm.$emit('changed');
    await flushPromises();
    expect(route.query).toMatchObject({ projectId, questionnaireId: 'paper-two', roundId: created.roundId });
    expect(listRoundStores).toHaveBeenLastCalledWith(created.roundId);
    expect(openRoster).not.toHaveBeenCalled();
  });

  it('按名称或编码搜索门店时保留状态筛选，清空恢复本轮结果', async () => {
    const wrapper = await open();
    await wrapper
      .findAll('.task-filters button')
      .find((button) => button.text().startsWith('执行中'))!
      .trigger('click');
    const search = wrapper.get('input[placeholder="搜索门店名称 / 编码"]');
    await search.setValue('  门店乙  ');
    await wrapper.get('.task-search').trigger('submit');
    await flushPromises();
    expect(listTask).toHaveBeenLastCalledWith(
      expect.objectContaining({
        projectId,
        roundId: 'newer',
        pageNum: 1,
        statuses: 'ready,doing,returned',
        keyword: '门店乙'
      })
    );
    await search.setValue('S001');
    await wrapper.get('.task-search').trigger('submit');
    await flushPromises();
    expect(vi.mocked(listTask).mock.lastCall?.[0]).toHaveProperty('keyword', 'S001');
    await search.setValue('');
    await wrapper.get('.task-search').trigger('submit');
    await flushPromises();
    expect(vi.mocked(listTask).mock.lastCall?.[0]).not.toHaveProperty('keyword');
  });

  it('拒绝跨项目的轮次深链接', async () => {
    route.query = { projectId, roundId: 'foreign', tab: 'dispatch' };
    const wrapper = await open([...permissions, 'gs:dispatch:list']);
    expect(wrapper.get('.detail-empty').text()).toContain('该轮次不属于当前项目或不可查看');
    expect(listTask).not.toHaveBeenCalled();
    expect(listRoundStores).not.toHaveBeenCalled();
  });

  it('用旧轮次的迟到响应时保持当前名单', async () => {
    let finishRound: (value: any) => void = () => {};
    vi.mocked(listTask).mockReturnValueOnce(
      new Promise((resolve) => {
        finishRound = resolve;
      }) as any
    );
    const wrapper = await open();
    route.query = { projectId, roundId: 'older', questionnaireId: 'paper-one' };
    await flushPromises();
    finishRound({ rows: [{ taskId: 'stale', roundId: 'newer', storeName: '旧请求结果' }], total: 1 });
    await flushPromises();
    expect(wrapper.text()).toContain('待测门店甲');
    expect(wrapper.text()).not.toContain('旧请求结果');
  });

  it('只有项目列表权限时分页校验归属，并隐藏受限操作', async () => {
    vi.mocked(listProject)
      .mockResolvedValueOnce({ rows: [{ projectId: '1' }], total: 101 } as any)
      .mockResolvedValueOnce({ rows: [project], total: 101 } as any);
    const wrapper = await open(['gs:questionnaire:list']);
    expect(getProject).not.toHaveBeenCalled();
    expect(listProject).toHaveBeenCalledTimes(2);
    expect(listRound).not.toHaveBeenCalled();
    expect(getTaskStatusCounts).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('无权查看审查轮次');
    expect(wrapper.find('[aria-label="创建审查轮次"]').exists()).toBe(false);
  });

  it('归档项目明确显示状态，不提供创建按钮', async () => {
    vi.mocked(getProject).mockResolvedValue({ data: { ...project, status: '1' } } as any);
    const wrapper = await open();
    expect(wrapper.get('.page-header').text()).toContain('已归档');
    expect(wrapper.find('[aria-label="创建审查轮次"]').exists()).toBe(false);
  });

  it('项目已失效时允许返回，避免发起无范围请求', async () => {
    vi.mocked(listProject).mockResolvedValue({ rows: [], total: 0 } as any);
    const wrapper = await open(['gs:round:list']);
    expect(wrapper.text()).toContain('项目不存在或没有查看权限');
    expect(listRound).not.toHaveBeenCalled();
    await wrapper.get('button').trigger('click');
    expect(wrapper.emitted('back')).toHaveLength(1);
  });
});
