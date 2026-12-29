import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import PageHeader from '../PageHeader.vue';
import ListFilterActions from '../ListFilterActions.vue';

describe('列表标题和筛选', () => {
  it('空结果仍显示 0，未提供合计的树表只显示标题', async () => {
    const header = mount(PageHeader, { props: { title: '门店库' }, slots: { actions: '<button>新增门店</button>' } });
    expect(header.find('.total').exists()).toBe(false);
    await header.setProps({ total: 0 });
    expect(header.get('.total').text()).toBe('· 共 0 条');
    await header.setProps({ total: 12, unit: '家' });
    expect(header.get('.total').text()).toBe('· 共 12 家');
    expect(header.get('.actions button').text()).toBe('新增门店');
  });

  it('收起时保留字段，搜索才更新条件数，布尔值和日期区间按条件计数', async () => {
    const filters = mount(ListFilterActions, {
      props: { values: [], loading: false },
      slots: { more: '<input />' },
      global: {
        stubs: {
          ElFormItem: { template: '<div><slot /></div>' },
          ElButton: { template: '<button><slot /></button>' },
          ElIcon: true
        }
      }
    });
    const toggle = filters.get('button');
    expect(toggle.attributes('aria-expanded')).toBe('false');
    await toggle.trigger('click');
    expect(toggle.attributes('aria-expanded')).toBe('true');
    const field = filters.get('input').element;
    await filters.setProps({ values: [false, 0, ['2026-11-01', '2026-12-01'], '', undefined] });
    expect(toggle.text()).toBe('更多筛选');
    await filters.setProps({ loading: true });
    await filters.setProps({ loading: false });
    await toggle.trigger('click');
    expect(toggle.text()).toBe('更多筛选（3）');
    expect(filters.get('input').element).toBe(field);
    await filters.setProps({ values: [['', ''], [], null], loading: true });
    expect(toggle.text()).toBe('更多筛选');
  });
});
