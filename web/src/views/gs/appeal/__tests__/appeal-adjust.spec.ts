import { describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus, { ElCollapse, ElInputNumber } from 'element-plus';
import { adjustAppeal, previewAppeal } from '@/api/gs/appeal';
import type { AppealQuestion } from '@/api/gs/appeal/types';
import AppealAdjust from '../components/AppealAdjust.vue';

vi.mock('@/api/gs/appeal', () => ({ adjustAppeal: vi.fn(), previewAppeal: vi.fn() }));

describe('申诉改分题干搜索', () => {
  it('恢复折叠状态，保留隐藏题修改、备注及裁定说明，并按完整题库预览和确认', async () => {
    const questions: AppealQuestion[] = [
      { questionKey: 'a', moduleKey: 'm1', title: '服务[态度]', kind: 'text', valueEditable: true, answer: '原答案' },
      { questionKey: 'b', moduleKey: 'm2', title: '环境评分', kind: 'single', judgeEditable: true, judged: 3, maxScore: 5 }
    ];
    const confirm = vi.fn().mockResolvedValue(true);
    const msgWarning = vi.fn();
    vi.mocked(previewAppeal).mockResolvedValue({ data: { questions: [], modules: [], total: 8, currentTotal: 6 } } as any);
    vi.mocked(adjustAppeal).mockResolvedValue({} as any);
    const wrapper = mount(AppealAdjust, {
      props: { appealId: 'appeal-1', questions },
      global: { plugins: [ElementPlus], config: { globalProperties: { $modal: { confirm, msgWarning, msgSuccess: vi.fn() } } } }
    });
    const search = wrapper.get('input[placeholder="搜索题干关键词"]');
    const collapse = () => wrapper.getComponent(ElCollapse);
    collapse().vm.$emit('update:modelValue', ['m1']);
    await flushPromises();
    await search.setValue('[态度]');
    expect(wrapper.get('mark').text()).toBe('[态度]');
    expect(wrapper.text()).toContain('匹配 1 道题');
    expect(collapse().props('modelValue')).toEqual(['m1']);
    await wrapper.get('.q-edit input').setValue('新答案');
    await wrapper.get('.q-comment input').setValue('答案备注');
    await wrapper.get('textarea').setValue('裁定依据');

    await search.setValue('环境');
    expect(collapse().props('modelValue')).toEqual(['m2']);
    expect(wrapper.findAll('.q-title').map((q) => q.text())).toEqual(['环境评分']);
    const number = wrapper.getComponent(ElInputNumber);
    number.vm.$emit('update:modelValue', 4);
    number.vm.$emit('change', 4, 3);
    await wrapper.get('.q-comment input').setValue('判定备注');

    await search.setValue('不存在');
    expect(wrapper.text()).toContain('没有匹配的题目');
    await search.setValue('');
    expect(collapse().props('modelValue')).toEqual(['m1']);
    expect(wrapper.get('.q-edit input').element).toHaveProperty('value', '新答案');
    expect(wrapper.get('.q-comment input').element).toHaveProperty('value', '答案备注');
    expect(wrapper.get('textarea').element).toHaveProperty('value', '裁定依据');

    await search.setValue('环境');
    const expected = {
      note: '裁定依据',
      items: [
        { questionKey: 'a', value: '新答案', judged: null, comment: '答案备注' },
        { questionKey: 'b', value: null, judged: 4, comment: '判定备注' }
      ]
    };
    const click = async (label: string) => {
      await wrapper.findAll('button').find((button) => button.text() === label)!.trigger('click');
      await flushPromises();
    };
    await click('预览');
    expect(previewAppeal).toHaveBeenCalledWith('appeal-1', expected);
    await click('确认改分');
    expect(confirm).toHaveBeenCalledWith(expect.stringContaining('2 道题'));
    expect(adjustAppeal).toHaveBeenCalledWith('appeal-1', expected);
    expect(msgWarning).not.toHaveBeenCalled();
    expect(wrapper.emitted('done')).toHaveLength(1);
    wrapper.unmount();
  });
});
