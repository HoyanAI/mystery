import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus from 'element-plus';
import request from '@/utils/request';
import Role from '../../role/index.vue';
import TenantPackage from '../../tenantPackage/index.vue';

vi.mock('@/utils/request', () => ({ default: vi.fn() }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

enableAutoUnmount(afterEach);
beforeEach(() => {
  for (const name of ['getCurrentInstance', 'ref', 'shallowRef', 'reactive', 'toRefs', 'onMounted'] as const) vi.stubGlobal(name, Vue[name]);
  vi.stubGlobal('useRouter', () => ({}));
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});

describe('授权弹窗提交', () => {
  it.each([
    { page: Role, path: '/system/role', tree: 'roleMenuTreeselect', row: { roleId: 7, roleName: '前台', roleKey: 'dispatch', roleSort: 1 } },
    {
      page: TenantPackage,
      path: '/system/tenant/package',
      tree: 'tenantPackageMenuTreeselect',
      row: { packageId: 7, packageName: '基础版', menuIds: '23000,23060' }
    }
  ])('$path 编辑后重新新增，提交各自的真实菜单编号', async ({ page, path, tree, row }) => {
    const menus = [
      { id: 23000, label: '问卷', children: [{ id: 23060, label: '问卷设计器' }] },
      { id: 24000, label: '轮次与任务', children: [{ id: 24020, label: '轮次' }] }
    ];
    const writes: unknown[] = [];
    vi.mocked(request).mockImplementation(async ({ url, method, data }) => {
      if (url === path + '/list') return { rows: [{ ...row, status: '0' }], total: 1 };
      if (url === path + '/7') return { data: { ...row, menuCheckStrictly: true } };
      if (url === '/system/menu/' + tree + '/7') return { data: { menus, checkedKeys: ['23060'] } };
      if (url === '/system/menu/treeselect') return { data: menus };
      if (url !== path) throw new Error('意外请求 ' + url);
      writes.push({ method, menuIds: [...data.menuIds].sort(), linked: data.menuCheckStrictly });
      return { code: 200 };
    });
    const wrapper = mount(page, {
      global: {
        plugins: [ElementPlus],
        directives: { hasPermi: () => {} },
        config: {
          globalProperties: {
            animate: { searchAnimate: {} },
            $t: (key: string) => key,
            $modal: { msgSuccess: vi.fn() },
            useDict: () => Vue.reactive({ sys_normal_disable: [] }),
            addDateRange: (query: unknown) => query,
            parseTime: () => ''
          }
        },
        stubs: {
          QuestionFilled: true,
          RightToolbar: true,
          Pagination: true,
          ElDialog: { props: ['modelValue'], template: '<div v-if="modelValue" class="dialog"><slot/><slot name="footer"/></div>' }
        }
      }
    });
    await flushPromises();
    const click = async (selector: string) => {
      await wrapper.get(selector).trigger('click');
      await flushPromises();
    };
    await click('.el-table__body button.is-link');
    await click('.dialog-footer button.el-button--primary');
    expect(writes).toEqual([{ method: 'put', menuIds: [23000, 23060], linked: true }]);

    await click('.page-header .actions button.el-button--primary');
    for (const field of wrapper.findAll('.dialog .el-form-item.is-required input[placeholder]')) await field.setValue('QA');
    await click('.dialog [data-key="gs-project-group"] .el-tree-node__label');
    await wrapper.get('.dialog [data-key="24020"] input').setValue(true);
    await click('.dialog-footer button.el-button--primary');
    expect(writes[1]).toEqual({ method: 'post', menuIds: [24000, 24020], linked: true });
  });
});
