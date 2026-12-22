import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus, { ElSelect } from 'element-plus';
import { getProject, listProject } from '@/api/gs/project';
import { addQuestionnaire, getQuestionnaire, listQuestionnaire } from '@/api/gs/questionnaire';
import { checkPermi } from '@/utils/permission';
import Questionnaires from '../index.vue';
import { DESIGNER_PATH } from '../designerPath';

vi.mock('@/api/gs/project', () => ({ getProject: vi.fn(), listProject: vi.fn() }));
vi.mock('@/api/gs/questionnaire', () => ({ listQuestionnaire: vi.fn(), getQuestionnaire: vi.fn(), addQuestionnaire: vi.fn() }));
vi.mock('@/utils/request', () => ({ globalHeaders: () => ({}) }));
vi.mock('@/utils/permission', () => ({ checkPermi: vi.fn() }));
vi.mock('../../common/tenant', () => ({ isDefaultTenant: () => false }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

const push = vi.fn();
const project = { projectId: '9212345678901234567', projectName: '测试项目', status: '0', contractInfo: '', remark: '' };
const projectReturn = `/gs-questionnaire/project?projectId=${project.projectId}&tab=questionnaires&roundId=900`;
const row = { questionnaireId: '100', questionnaireName: '测试问卷', scoreMode: 'pass_rate', status: '0', latestVersionNo: 0, projectId: project.projectId };
enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  vi.stubGlobal('useRouter', () => ({ push }));
  vi.stubGlobal('useRoute', () => ({ fullPath: projectReturn }));
  for (const name of ['getCurrentInstance', 'ref', 'reactive', 'toRefs', 'computed', 'onMounted', 'onActivated', 'onDeactivated', 'onBeforeUnmount'] as const) {
    vi.stubGlobal(name, Vue[name]);
  }
  vi.mocked(listQuestionnaire).mockResolvedValue({ rows: [row], total: 1 } as any);
  vi.mocked(listProject).mockResolvedValue({ rows: [project], total: 1 } as any);
  vi.mocked(getQuestionnaire).mockResolvedValue({ data: row } as any);
  vi.mocked(addQuestionnaire).mockResolvedValue({ data: '101' } as any);
});
afterEach(() => { vi.unstubAllGlobals(); });

async function openPage(status?: string) {
  const wrapper = mount(Questionnaires, {
    props: status ? { project: { ...project, status } } : {},
    global: {
      plugins: [ElementPlus],
      directives: { hasPermi: () => {} },
      config: { globalProperties: { animate: { searchAnimate: {} }, parseTime: () => '', $modal: { msgSuccess: vi.fn() } } },
      stubs: {
        ElDialog: {
          props: ['modelValue'],
          template: '<section v-if="modelValue" class="dialog"><slot /><slot name="footer" /></section>'
        },
        'i-ep-upload-filled': true, RightToolbar: true, Pagination: true
      }
    }
  });
  await flushPromises();
  const button = (text: string) => wrapper.findAll('button').find(b => b.text().replace(/\s/g, '') === text)!;
  const click = async (text: string) => {
    await button(text).trigger('click');
    await flushPromises();
  };
  return { wrapper, button, click };
}

describe('项目中的问卷管理', () => {
  it.each([
    ['0', 0, '草稿', '未发布', undefined],
    ['0', 1, '已发布', 'v1', '停用'],
    ['1', 1, '停用', 'v1', '启用'],
    ['1', 0, '停用', '未发布', '启用']
  ] as const)('整卷开关 %s、最新版本 %i 时显示%s', async (status, latestVersionNo, label, version, action) => {
    vi.mocked(listQuestionnaire).mockResolvedValue({ rows: [{ ...row, status, latestVersionNo }], total: 1 } as any);
    const { wrapper } = await openPage();
    const record = wrapper.get('.el-table__row');
    expect(record.get('.el-tag').text()).toBe(label);
    expect(record.text()).toContain(version);
    const actions = record.findAll('button').map(b => b.text()).filter(text => ['停用', '启用'].includes(text));
    expect(actions).toEqual(action ? [action] : []);
  });

  it('项目内按问卷状态筛选，重置保留项目并清除状态', async () => {
    const { wrapper, click } = await openPage('0');
    for (const status of ['draft', 'published', 'disabled']) {
      wrapper.getComponent(ElSelect).vm.$emit('update:modelValue', status);
      await click('搜索');
      expect(listQuestionnaire).toHaveBeenLastCalledWith(expect.objectContaining({ projectId: project.projectId, status, pageNum: 1 }));
    }
    await click('重置');
    expect(listQuestionnaire).toHaveBeenLastCalledWith(expect.objectContaining({ projectId: project.projectId, status: '' }));
  });

  it.each([true, false])('新增、重置都锁定当前项目；设计权限为 %s 时按授权跳转', async (editable) => {
    vi.mocked(checkPermi).mockReturnValue(editable);
    const { wrapper, click } = await openPage('0');
    await click('重置');
    expect(listQuestionnaire).toHaveBeenLastCalledWith(expect.objectContaining({ projectId: project.projectId }));
    await click('新增');
    expect(wrapper.get('.dialog').text()).toContain(project.projectName);
    expect(wrapper.get('.dialog').findComponent(ElSelect).exists()).toBe(false);
    await wrapper.get('.dialog input').setValue('新卷');
    await click('确定');
    expect(addQuestionnaire).toHaveBeenCalledWith(expect.objectContaining({ projectId: project.projectId, questionnaireName: '新卷' }));
    expect(listProject).not.toHaveBeenCalled();
    expect(getProject).not.toHaveBeenCalled();
    if (editable) expect(push).toHaveBeenCalledWith({ path: DESIGNER_PATH, query: { id: '101', projectId: project.projectId, projectReturn } });
    else expect(push).not.toHaveBeenCalled();
  });

  it('归档项目不新增，修改入口归入设计并带上原项目路径', async () => {
    const { wrapper, button, click } = await openPage('1');
    expect(button('新增').attributes('disabled')).toBeDefined();
    expect(button('设计')).toBeDefined();
    expect(button('修改')).toBeUndefined();
    await click('设计');
    expect(push).toHaveBeenCalledWith({ path: DESIGNER_PATH, query: { id: '100', projectId: project.projectId, projectReturn } });
  });

  it('独立入口仍可筛选项目，默认不限制项目', async () => {
    const { wrapper, click } = await openPage();
    expect(listProject).toHaveBeenCalled();
    expect(listQuestionnaire).toHaveBeenCalledWith(expect.objectContaining({ projectId: undefined }));
    wrapper.getComponent(ElSelect).vm.$emit('update:modelValue', project.projectId);
    await click('搜索');
    expect(listQuestionnaire).toHaveBeenLastCalledWith(expect.objectContaining({ projectId: project.projectId }));
  });
});
