import { afterEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, mount } from '@vue/test-utils';
import { computed } from 'vue';
import ElementPlus from 'element-plus';
import GsOptionsEditor from '../kit/GsOptionsEditor.vue';

enableAutoUnmount(afterEach);
afterEach(() => vi.unstubAllGlobals());

describe('问卷选项编辑器', () => {
  it('删到两个选项时禁用删除，添加后可以继续删除', async () => {
    vi.stubGlobal('computed', computed);
    const options = [{ label: '甲', value: 'o1', score: 1 }, { label: '乙', value: 'o2', score: 2 }, { label: '丙', value: 'o3', score: 3 }];
    const wrapper = mount(GsOptionsEditor, { props: { modelValue: options }, global: { plugins: [ElementPlus] } });
    const remove = () => wrapper.get('button[aria-label="删除第 3 个选项"]');
    await remove().trigger('click');
    const remaining = wrapper.emitted('update:modelValue')![0][0] as typeof options;
    expect(remaining).toEqual(options.slice(0, 2));
    await wrapper.setProps({ modelValue: remaining });
    const last = wrapper.get('button[aria-label="删除第 1 个选项"]');
    expect(last.attributes('disabled')).toBeDefined();
    expect(wrapper.get('button[aria-label="删除第 2 个选项"]').attributes('disabled')).toBeDefined();
    await last.trigger('click');
    expect(wrapper.emitted('update:modelValue')).toHaveLength(1);
    await wrapper.get('button[aria-label="添加选项"]').trigger('click');
    const added = wrapper.emitted('update:modelValue')![1][0] as typeof options;
    await wrapper.setProps({ modelValue: added });
    expect(remove().attributes('disabled')).toBeUndefined();
  });

  it('已有零或一个选项的草稿提示补充选项，允许添加恢复', async () => {
    vi.stubGlobal('computed', computed);
    const wrapper = mount(GsOptionsEditor, { props: { modelValue: [] }, global: { plugins: [ElementPlus] } });
    expect(wrapper.get('[role="alert"]').text()).toBe('请至少添加两个选项');
    await wrapper.get('button[aria-label="添加选项"]').trigger('click');
    const added = wrapper.emitted('update:modelValue')![0][0] as Array<{ label: string; value: string; score: number }>;
    await wrapper.setProps({ modelValue: added });
    expect(wrapper.get('[role="alert"]').text()).toBe('请至少添加两个选项');
    await wrapper.get('button[aria-label="添加选项"]').trigger('click');
    const restored = wrapper.emitted('update:modelValue')![1][0] as typeof added;
    await wrapper.setProps({ modelValue: restored });
    expect(wrapper.find('[role="alert"]').exists()).toBe(false);
    expect(wrapper.get('button[aria-label="删除第 1 个选项"]').attributes('disabled')).toBeDefined();
  });
});
