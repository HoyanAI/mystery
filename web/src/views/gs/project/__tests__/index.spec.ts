import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus, { ElSelect, ElTable } from 'element-plus';
import { addProject, changeProjectStatus, delProject, getProject, listProject, updateProject } from '@/api/gs/project';
import type { ProjectVO } from '@/api/gs/project/types';
import { checkPermi } from '@/utils/permission';
import Project from '../index.vue';

vi.mock('@/api/gs/project', () => ({
  listProject: vi.fn(),
  getProject: vi.fn(),
  addProject: vi.fn(),
  updateProject: vi.fn(),
  delProject: vi.fn(),
  changeProjectStatus: vi.fn()
}));
vi.mock('@/utils/permission', () => ({ checkPermi: vi.fn() }));
vi.mock('../../common/tenant', () => ({ isDefaultTenant: () => false, BRAND_TENANT_TIP_QUESTIONNAIRE: '' }));
vi.mock('../ProjectWorkspace.vue', () => ({
  default: { props: ['projectId'], emits: ['back'], template: '<button class="workspace" @click="$emit(\'back\')">{{ projectId }}</button>' }
}));
vi.mock('vue-router', () => ({ useRoute: () => route, useRouter: () => ({ push }) }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

const width = Vue.ref(1000);
vi.mock('@vueuse/core', async (original) => ({ ...(await original<object>()), useElementSize: () => ({ width }) }));

const projectPath = '/gs-questionnaire/project';
const route = Vue.reactive({ path: projectPath, query: {} as Record<string, string> });
const push = vi.fn((location: { path: string; query?: Record<string, string> }) => {
  route.path = location.path;
  route.query = location.query ?? {};
});
const row = {
  projectId: '9212345678901234567',
  projectName: '服务巡检',
  status: '0',
  contractInfo: '原合同内容',
  remark: '原项目备注'
};

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  width.value = 1000;
  route.path = projectPath;
  route.query = {};
  push.mockImplementation((location) => {
    route.path = location.path;
    route.query = location.query ?? {};
  });
  vi.stubGlobal('useRoute', () => route);
  vi.stubGlobal('useRouter', () => ({ push }));
  for (const name of [
    'getCurrentInstance',
    'ref',
    'reactive',
    'toRefs',
    'computed',
    'watch',
    'onMounted',
    'onUnmounted',
    'onBeforeUnmount'
  ] as const) {
    vi.stubGlobal(name, Vue[name]);
  }
});
afterEach(() => vi.unstubAllGlobals());

const Dropdown = { template: '<div class="test-dropdown"><slot /><slot name="dropdown" /></div>' };
const DropdownItem = { template: '<button class="test-menu-item"><slot /></button>' };

async function openPage(rows: Array<Partial<ProjectVO>>, permissions: string[] = []) {
  vi.mocked(listProject).mockResolvedValue({ rows, total: rows.length } as any);
  vi.mocked(checkPermi).mockImplementation((codes) => codes.some((code) => permissions.includes(code)));
  const wrapper = mount(Project, {
    global: {
      plugins: [ElementPlus],
      directives: {
        hasPermi: {
          mounted: (el, { value }) => {
            if (!value.some((code: string) => permissions.includes(code))) el.remove();
          }
        }
      },
      config: {
        globalProperties: {
          animate: { searchAnimate: {} },
          parseTime: () => '',
          $modal: { confirm: async () => true, msgSuccess: vi.fn() }
        }
      },
      stubs: {
        ElDialog: { props: ['modelValue'], template: '<section v-if="modelValue" class="test-dialog"><slot /><slot name="footer" /></section>' },
        ElDrawer: { props: ['modelValue'], template: '<section v-if="modelValue" class="test-drawer"><slot /><slot name="footer" /></section>' },
        ElDropdown: Dropdown,
        ElDropdownMenu: { template: '<div><slot /></div>' },
        ElDropdownItem: DropdownItem,
        RightToolbar: true,
        Pagination: true
      }
    }
  });
  await flushPromises();
  return wrapper;
}

const normalized = (str: string) => str.replace(/\s/g, '');

describe('项目列表执行概况', () => {
  it('按接口真实统计展示项目状态、执行中轮次及已放行进度', async () => {
    const wrapper = await openPage([{ ...row, runningRoundCount: '3', releasedTaskCount: '2', taskCount: '8' }]);
    const record = wrapper.get('.el-table__row');
    expect(record.text()).toContain('进行中');
    expect(record.get('.metric-value').text()).toBe('3');
    expect(normalized(record.get('.project-progress-cell').text())).toContain('2/8');
    expect(record.text()).toContain('25%');
  });

  it('窄屏将统计并入项目单元格且从更多菜单进入', async () => {
    width.value = 600;
    const wrapper = await openPage([{ ...row, runningRoundCount: 2, releasedTaskCount: 1, taskCount: 4 }]);
    const record = wrapper.get('.el-table__row');
    expect(record.get('.project-compact-meta').text()).toContain('执行中 2 轮');
    expect(normalized(record.get('.project-progress-cell').text())).toContain('已放行1/4');
    expect(record.get('.project-progress-cell').text()).toContain('25%');
    await record
      .findAll('.test-menu-item')
      .find((item) => normalized(item.text()) === '进入项目')!
      .trigger('click');
    await flushPromises();
    expect(push).toHaveBeenLastCalledWith({ path: projectPath, query: { projectId: row.projectId } });
  });

  it('区分真实零、无任务及统计字段缺失', async () => {
    const wrapper = await openPage([
      { ...row, runningRoundCount: 0, releasedTaskCount: 0, taskCount: 0 },
      { ...row, projectId: '2', projectName: '缺失统计', runningRoundCount: null, releasedTaskCount: null, taskCount: null },
      { ...row, projectId: '3', projectName: '旧接口' },
      { ...row, projectId: '4', projectName: '尚未放行', runningRoundCount: 0, releasedTaskCount: 0, taskCount: 4 }
    ]);
    const [zero, missing, legacy, unreleased] = wrapper.findAll('.el-table__row');
    expect(zero.get('.metric-value').text()).toBe('0');
    expect(zero.text()).toContain('暂无任务');
    for (const record of [missing, legacy]) {
      const cells = record.findAll('td');
      expect(cells[3].text()).toBe('—');
      expect(cells[4].text()).toBe('—');
      expect(record.text()).not.toContain('暂无任务');
      expect(record.text()).not.toContain('0%');
    }
    expect(normalized(unreleased.get('.project-progress-cell').text())).toContain('0/4');
    expect(unreleased.text()).toContain('0%');
  });
});

describe('项目列表操作', () => {
  it.each([
    [[], ['查看资料']],
    [['gs:project:edit'], ['查看资料', '修改', '归档']],
    [['gs:project:remove'], ['查看资料', '删除']],
    [
      ['gs:project:edit', 'gs:project:remove'],
      ['查看资料', '修改', '归档', '删除']
    ]
  ])('按权限展示更多菜单（权限 %j）', async (permissions, expected) => {
    const wrapper = await openPage([row], permissions);
    const record = wrapper.get('.el-table__row');
    expect(record.findAll('.test-menu-item').map((item) => normalized(item.text()))).toEqual(expected);
    expect(record.text()).toContain('进入项目');
  });

  it.each([false, true])('批量删除仅向有删除权限且勾选项目的岗位展示（权限 %s）', async (canRemove) => {
    const wrapper = await openPage([row], canRemove ? ['gs:project:remove'] : []);
    const batch = () => wrapper.findAll('button').find((button) => normalized(button.text()) === '批量删除');
    expect(batch()).toBeUndefined();
    wrapper.getComponent(ElTable).vm.$emit('selection-change', [row]);
    await flushPromises();
    expect(Boolean(batch())).toBe(canRemove);
    if (canRemove) {
      await batch()!.trigger('click');
      await flushPromises();
      expect(delProject).toHaveBeenCalledWith([row.projectId]);
    }
  });

  it('已归档项目的编辑权限对应恢复操作', async () => {
    const wrapper = await openPage([{ ...row, status: '1' }], ['gs:project:edit']);
    const record = wrapper.get('.el-table__row');
    expect(record.text()).toContain('已归档');
    expect(record.findAll('.test-menu-item').map((item) => normalized(item.text()))).toEqual(['查看资料', '修改', '恢复']);
  });

  it('查看资料使用列表原值，不请求项目查询接口且不触发修改', async () => {
    const wrapper = await openPage([row]);
    const item = wrapper
      .get('.el-table__row')
      .findAll('.test-menu-item')
      .find((button) => normalized(button.text()) === '查看资料')!;
    await item.trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain(row.contractInfo);
    expect(wrapper.text()).toContain(row.remark);
    expect(getProject).not.toHaveBeenCalled();
    expect(addProject).not.toHaveBeenCalled();
    expect(updateProject).not.toHaveBeenCalled();
    expect(changeProjectStatus).not.toHaveBeenCalled();
    expect(delProject).not.toHaveBeenCalled();
  });

  it.each(['服务巡检', '进入项目'])('点击 %s 沿用项目路由，返回后保留已选筛选条件', async (entry) => {
    const wrapper = await openPage([row]);
    await wrapper.get('input[placeholder="请输入项目名称"]').setValue('巡检');
    wrapper.getComponent(ElSelect).vm.$emit('update:modelValue', '0');
    await wrapper
      .findAll('button')
      .find((button) => normalized(button.text()) === '搜索')!
      .trigger('click');
    await flushPromises();
    expect(listProject).toHaveBeenLastCalledWith(expect.objectContaining({ projectName: '巡检', status: '0', pageNum: 1, includeProgress: true }));

    const action = wrapper
      .get('.el-table__row')
      .findAll('button, a')
      .find((button) => normalized(button.text()) === entry)!;
    await action.trigger('click');
    await flushPromises();
    expect(push).toHaveBeenLastCalledWith({ path: projectPath, query: { projectId: row.projectId } });
    expect(wrapper.get('.workspace').text()).toBe(row.projectId);
    await wrapper.get('.workspace').trigger('click');
    await flushPromises();
    expect(push).toHaveBeenLastCalledWith({ path: projectPath });
    expect(listProject).toHaveBeenLastCalledWith(expect.objectContaining({ projectName: '巡检', status: '0' }));
    await wrapper
      .findAll('button')
      .find((button) => normalized(button.text()) === '重置')!
      .trigger('click');
    await flushPromises();
    expect(listProject).toHaveBeenLastCalledWith(expect.objectContaining({ projectName: '', status: '', pageNum: 1 }));
  });
});
