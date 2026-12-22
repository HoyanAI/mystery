import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import { reactive } from 'vue';
import ElementPlus from 'element-plus';
import { getProject, listProject } from '@/api/gs/project';
import { listRound, listRoundStores } from '@/api/gs/round';
import { listQuestionnaire } from '@/api/gs/questionnaire';
import { getTaskStatusCounts, listTask } from '@/api/gs/task';
import { checkPermi } from '@/utils/permission';
import Workspace from '../ProjectWorkspace.vue';

const { routeState, push, replace, openCreate, openRoster } = vi.hoisted(() => ({
  routeState: { path: '/gs/project', query: {} as Record<string, string | undefined> },
  push: vi.fn(),
  replace: vi.fn(),
  openCreate: vi.fn(),
  openRoster: vi.fn()
}));

vi.mock('vue-router', () => ({ useRoute: () => route, useRouter: () => ({ push, replace }) }));
vi.mock('@/api/gs/project', () => ({ getProject: vi.fn(), listProject: vi.fn() }));
vi.mock('@/api/gs/round', () => ({ listRound: vi.fn(), listRoundStores: vi.fn() }));
vi.mock('@/api/gs/questionnaire', () => ({ listQuestionnaire: vi.fn() }));
vi.mock('@/api/gs/task', () => ({ getTaskStatusCounts: vi.fn(), listTask: vi.fn() }));
vi.mock('@/utils/permission', () => ({ checkPermi: vi.fn() }));
vi.mock('../../questionnaire/index.vue', () => ({ default: { props: ['project'], template: '<div>问卷-{{ project.projectId }}</div>' } }));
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
  { projectId, questionnaireId: 'paper-one', roundId: 'same-date', roundName: '同日后列轮次', startDate: '2026-12-01', status: 'finished', storeCount: 3 },
  { projectId, questionnaireId: 'paper-two', roundId: 'repeat', roundName: '复查轮次', startDate: '2026-12-22', status: 'draft', storeCount: 1 }
];
const permissions = ['gs:project:query', 'gs:questionnaire:list', 'gs:questionnaire:query', 'gs:round:list', 'gs:round:add', 'gs:round:query', 'gs:task:list'];

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  route.query = { projectId };
  push.mockImplementation((location) => { route.query = location.query; });
  replace.mockImplementation((location) => { route.query = location.query; });
  vi.mocked(getProject).mockResolvedValue({ data: project } as any);
  vi.mocked(listQuestionnaire).mockResolvedValue({ rows: papers, total: papers.length } as any);
  vi.mocked(listRound).mockResolvedValue({ rows: rounds, total: rounds.length } as any);
  vi.mocked(listRoundStores).mockResolvedValue({ data: [{ id: 'entry', storeName: '待测门店甲', basePrice: '200.00' }] } as any);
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

describe('项目问卷树与轮次详情', () => {
  it('汇总跨页可见项目数据，并进入第一个有轮次问卷的最新轮次', async () => {
    vi.mocked(listRound).mockResolvedValueOnce({ rows: [rounds[0]], total: 101 } as any)
      .mockResolvedValueOnce({ rows: [...rounds.slice(1), { ...rounds[3], projectId: '2', roundId: 'foreign' }], total: 101 } as any);
    const wrapper = await open();
    expect(getProject).toHaveBeenCalledWith(projectId);
    expect(listRound).toHaveBeenCalledTimes(2);
    expect(listRound).toHaveBeenLastCalledWith({ pageNum: 2, pageSize: 100, projectId });
    expect(wrapper.get('.round-heading').text()).toContain('十二月轮次');
    expect(wrapper.get('.round-node[aria-pressed="true"]').text()).toContain('十二月轮次');
    expect(wrapper.findAll('.stat-tile .value').map((value) => value.text())).toEqual(['3 份', '4 轮', '1 轮']);
    expect(wrapper.get('.project-progress').text()).toContain('已放行 3 / 7');
    expect(wrapper.text()).toContain('待派门店乙');
    expect(wrapper.text()).not.toContain('未确认邀请人');
    const executing = wrapper.findAll('.task-filters button').find((button) => button.text().startsWith('执行中'))!;
    expect(executing.text()).toContain('执行中 2');
    await executing.trigger('click');
    expect(listTask).toHaveBeenLastCalledWith(expect.objectContaining({ projectId, roundId: 'newer', statuses: 'gated,ready,doing,returned' }));
  });

  it('切问卷清空明细与筛选，选草稿只查名单并进入共用抽屉', async () => {
    const wrapper = await open();
    await wrapper.findAll('.questionnaire-node').find((button) => button.text().includes('门店复查'))!.trigger('click');
    expect(wrapper.get('.detail-empty').text()).toContain('选择一个轮次');
    expect(wrapper.find('.task-filters').exists()).toBe(false);
    await wrapper.get('.round-node').trigger('click');
    await flushPromises();
    expect(listRoundStores).toHaveBeenCalledWith('repeat');
    expect(wrapper.text()).toContain('待测门店甲');
    expect(wrapper.text()).not.toContain('待派门店乙');
    const roster = wrapper.findAll('.round-actions button').find((button) => button.text() === '名单')!;
    await roster.trigger('click');
    expect(openRoster).toHaveBeenCalledWith(expect.objectContaining({ roundId: 'repeat', projectId }));
  });

  it('管理问卷保留选中轮次，原样恢复到项目路由', async () => {
    route.query = { projectId, roundId: 'newer', questionnaireId: 'paper-one' };
    const wrapper = await open();
    await wrapper.findAll('.page-header button').find((button) => button.text() === '管理问卷')!.trigger('click');
    expect(push).toHaveBeenCalledWith({
      path: '/gs/project',
      query: { projectId, roundId: 'newer', questionnaireId: 'paper-one', tab: 'questionnaires' }
    });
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
    vi.mocked(listTask).mockReturnValueOnce(new Promise((resolve) => { finishRound = resolve; }) as any);
    const wrapper = await open();
    route.query = { projectId, roundId: 'older', questionnaireId: 'paper-one' };
    await flushPromises();
    finishRound({ rows: [{ taskId: 'stale', roundId: 'newer', storeName: '旧请求结果' }], total: 1 });
    await flushPromises();
    expect(wrapper.text()).toContain('待测门店甲');
    expect(wrapper.text()).not.toContain('旧请求结果');
  });

  it('只有项目列表权限时分页校验归属，并隐藏受限操作', async () => {
    vi.mocked(listProject).mockResolvedValueOnce({ rows: [{ projectId: '1' }], total: 101 } as any)
      .mockResolvedValueOnce({ rows: [project], total: 101 } as any);
    const wrapper = await open(['gs:questionnaire:list']);
    expect(getProject).not.toHaveBeenCalled();
    expect(listProject).toHaveBeenCalledTimes(2);
    expect(listRound).not.toHaveBeenCalled();
    expect(getTaskStatusCounts).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('无权查看审查轮次');
    expect(wrapper.text()).not.toContain('创建审查轮次');
  });

  it('归档项目明确显示状态，不提供创建按钮', async () => {
    vi.mocked(getProject).mockResolvedValue({ data: { ...project, status: '1' } } as any);
    const wrapper = await open();
    expect(wrapper.get('.page-header').text()).toContain('已归档');
    expect(wrapper.get('.page-header').text()).not.toContain('创建审查轮次');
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
