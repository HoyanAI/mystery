import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus from 'element-plus';
import { getProject, listProject } from '@/api/gs/project';
import { checkPermi } from '@/utils/permission';
import Workspace from '../ProjectWorkspace.vue';

vi.mock('@/api/gs/project', () => ({ getProject: vi.fn(), listProject: vi.fn() }));
vi.mock('@/utils/permission', () => ({ checkPermi: vi.fn() }));
vi.mock('../../questionnaire/index.vue', () => ({ __esModule: true, default: { props: ['project'], template: '<div>问卷-{{ project.projectId }}</div>' } }));
vi.mock('../../round/index.vue', () => ({ __esModule: true, default: { props: ['project'], template: '<div>轮次-{{ project.projectId }}</div>' } }));

const project = { projectId: '9123456789012345678', projectName: '甲项目', status: '0' };
const replace = vi.fn();
enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  for (const name of ['computed', 'ref', 'onMounted', 'onBeforeUnmount'] as const) vi.stubGlobal(name, Vue[name]);
  vi.stubGlobal('useRoute', () => ({ query: { tab: 'rounds' } }));
  vi.stubGlobal('useRouter', () => ({ replace }));
});
afterEach(() => { vi.unstubAllGlobals(); });

async function open(permissions: string[]) {
  vi.mocked(checkPermi).mockImplementation((codes: string[]) => codes.some(code => permissions.includes(code)));
  const wrapper = mount(Workspace, {
    props: { projectId: project.projectId },
    global: { plugins: [ElementPlus], directives: { hasPermi: () => {} } }
  });
  await flushPromises();
  return wrapper;
}

describe('项目内导航', () => {
  it('刷新按完整编号恢复项目与标签，切标签保留项目', async () => {
    vi.mocked(getProject).mockResolvedValue({ data: project } as any);
    const wrapper = await open(['gs:project:query', 'gs:questionnaire:list', 'gs:round:list']);
    expect(getProject).toHaveBeenCalledWith(project.projectId);
    expect(wrapper.text()).toContain('轮次-' + project.projectId);
    await wrapper.get('#tab-questionnaires').trigger('click');
    await flushPromises();
    expect(replace).toHaveBeenCalledWith({ query: { projectId: project.projectId, tab: 'questionnaires' } });
  });

  it('无项目详情权限时从分页列表定位，只挂载有权页签', async () => {
    vi.mocked(listProject).mockResolvedValueOnce({ rows: [{ projectId: '1' }], total: 101 } as any)
      .mockResolvedValueOnce({ rows: [project], total: 101 } as any);
    const wrapper = await open(['gs:questionnaire:list']);
    expect(getProject).not.toHaveBeenCalled();
    expect(listProject).toHaveBeenCalledTimes(2);
    expect(wrapper.text()).toContain('问卷-' + project.projectId);
    expect(wrapper.text()).not.toContain('轮次与任务');
  });

  it('失效的项目不回落到全部轮次，仍可返回列表', async () => {
    vi.mocked(listProject).mockResolvedValue({ rows: [], total: 0 } as any);
    const wrapper = await open(['gs:round:list']);
    expect(wrapper.text()).toContain('项目不存在或没有查看权限');
    expect(wrapper.text()).not.toContain('轮次与任务');
    await wrapper.get('button').trigger('click');
    expect(wrapper.emitted('back')).toHaveLength(1);
  });
});
