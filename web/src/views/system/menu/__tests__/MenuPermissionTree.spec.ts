import { mount } from '@vue/test-utils';
import { ElCheckbox, ElTree } from 'element-plus';
import { nextTick } from 'vue';
import { describe, expect, it } from 'vitest';
import type { MenuTreeOption, RoleMenuTree } from '@/api/system/menu/types';
import MenuPermissionTree from '../MenuPermissionTree.vue';

function menu(id: number | string, label: string, children?: MenuTreeOption[]): MenuTreeOption {
  return { id, label, children, parentId: 0, weight: 0 };
}

function sample() {
  return [
    menu(1, '系统管理', [menu(101, '角色管理')]),
    menu('23000', '问卷', [menu(23020, '项目'), menu(23040, '问卷', [menu(23041, '查询'), menu(23043, '编辑')]), menu(23060, '问卷设计器')]),
    menu(24000, '轮次与任务', [
      menu(24020, '轮次', [menu(24021, '查询'), menu(24022, '新增')]),
      menu(24040, '单店任务'),
      menu(24060, '执行配置'),
      menu(24080, '派店'),
      menu(24100, '邮件记录')
    ]),
    menu(25000, '审核')
  ];
}

function render(checkedKeys: RoleMenuTree['checkedKeys'] = [], linked = true, menus = sample()) {
  const wrapper = mount(MenuPermissionTree, {
    props: { source: { menus, checkedKeys }, modelValue: linked },
    global: { components: { ElCheckbox, ElTree }, mocks: { $t: (key: string) => key } }
  });
  const ids = () => wrapper.vm.getMenuIds().map(String).sort();
  const click = async (id: string | number) => {
    await wrapper.get(`[data-key="${id}"] > .el-tree-node__content input`).setValue(true);
    await nextTick();
  };
  const expand = async () => {
    await wrapper.findAllComponents(ElCheckbox)[0].get('input').setValue(true);
    await nextTick();
  };
  return { wrapper, ids, click, expand };
}

describe('租户套餐和角色菜单授权', () => {
  it('按侧栏合并展示，保留独立设计器，单选轮次不授予问卷目录', async () => {
    const { wrapper, ids, click, expand } = render();
    expect(wrapper.findAll('.el-tree-node__label').map((n) => n.text())).toEqual(['系统管理', '项目', '审核']);
    await expand();
    expect(wrapper.findAll('[data-key="gs-project-group"] .el-tree-node__label').map((n) => n.text())).toEqual([
      '项目',
      '项目',
      '问卷',
      '问卷设计器',
      '轮次',
      '单店任务',
      '品牌执行配置',
      '派店',
      '邮件记录'
    ]);
    await click(24020);
    expect(ids()).toEqual(['24000', '24020', '24021', '24022']);
  });

  it('编辑保留半选、树外授权和隐藏页，不把同页的其他按钮一并授权', () => {
    const { ids } = render(['23043', 23060, '101', '99999']);
    expect(ids()).toEqual(['1', '101', '23000', '23040', '23043', '23060', '99999']);
  });

  it('联动回显仅有页面、仅有目录的旧授权', () => {
    expect(render([24020, '23000']).ids()).toEqual(['23000', '24000', '24020']);
  });

  it('只返回一个目录时仍叫项目，全选不补另一侧目录', async () => {
    const { wrapper, ids, click } = render([], true, [sample()[1]]);
    expect(wrapper.get('.el-tree-node__label').text()).toBe('项目');
    await click('gs-project-group');
    expect(ids()).toEqual(['23000', '23020', '23040', '23041', '23043', '23060']);
  });

  it('关闭联动后，原目录、页面和按钮可独立授权，项目只选择目录', async () => {
    const { ids, click, expand } = render([23000, '24021'], false);
    expect(ids()).toEqual(['23000', '24021']);
    await expand();
    await click(23040);
    expect(ids()).toEqual(['23000', '23040', '24021']);
    await click('gs-project-group');
    expect(ids()).toEqual(['23000', '23040', '24000', '24021']);
  });

  it('切换父子联动再切回，原有半选按钮保持不变', async () => {
    const { wrapper, ids } = render([23041, '24022']);
    const before = ['23000', '23040', '23041', '24000', '24020', '24022'];
    for (const modelValue of [false, true]) {
      await wrapper.setProps({ modelValue });
      await nextTick();
      expect(ids()).toEqual(before);
    }
  });

  it.each([true, false])('全选再全不选仅操作树内真实编号，联动 %s', async (linked) => {
    const { wrapper, ids } = render(['99999'], linked);
    const toggle = wrapper.findAllComponents(ElCheckbox)[1].get('input');
    await toggle.setValue(true);
    expect(ids()).toEqual([
      '1',
      '101',
      '23000',
      '23020',
      '23040',
      '23041',
      '23043',
      '23060',
      '24000',
      '24020',
      '24021',
      '24022',
      '24040',
      '24060',
      '24080',
      '24100',
      '25000',
      '99999'
    ]);
    await toggle.setValue(false);
    expect(ids()).toEqual(['99999']);
  });
});
