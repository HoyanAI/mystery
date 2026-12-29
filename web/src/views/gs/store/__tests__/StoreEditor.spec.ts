import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { addStore, updateStore } from '@/api/gs/store';
import type { StoreForm } from '@/api/gs/store/types';
import StoreEditor from '../StoreEditor.vue';

vi.mock('@/api/gs/store', () => ({ addStore: vi.fn(), updateStore: vi.fn() }));
vi.mock('@/plugins/modal', () => ({ default: { msgSuccess: vi.fn() } }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.clearAllMocks();
});

function openEditor(initialStore?: StoreForm) {
  return mount(StoreEditor, {
    props: { modelValue: true, title: initialStore ? '修改门店' : '新增门店', initialStore },
    global: {
      plugins: [ElementPlus],
      stubs: {
        ElDialog: { template: '<section><slot /><slot name="footer" /></section>' }
      }
    }
  });
}

describe('门店编辑弹窗', () => {
  it('新增时必填校验、地区成对显示并按原有字段提交', async () => {
    const wrapper = openEditor();
    const submit = wrapper.get('.dialog-footer .el-button--primary');
    await submit.trigger('click');
    await flushPromises();
    expect(addStore).not.toHaveBeenCalled();
    await vi.waitFor(() => expect(wrapper.text()).toContain('城市不能为空'));

    expect(wrapper.findAll('.store-editor-field-half input').map((input) => input.attributes('placeholder'))).toEqual([
      '请输入门店编码',
      '请输入门店名称',
      '请输入省份',
      '请输入城市',
      '请输入大区',
      '请输入小区'
    ]);
    const fields = {
      门店编码: 'S1',
      门店名称: '测试一店',
      省份: '浙江',
      城市: '杭州',
      大区: '华东',
      小区: '杭州西区',
      地址: '测试地址'
    };
    for (const [label, value] of Object.entries(fields)) {
      await wrapper.get(`input[placeholder="请输入${label}"]`).setValue(value);
    }
    await wrapper.get('textarea').setValue('测试备注');
    await wrapper.get('input[type="radio"][value="1"]').setValue(true);
    await submit.trigger('click');
    await flushPromises();
    expect(addStore).toHaveBeenCalledWith({
      storeCode: 'S1',
      storeName: '测试一店',
      province: '浙江',
      city: '杭州',
      region: '华东',
      subRegion: '杭州西区',
      address: '测试地址',
      status: '1',
      remark: '测试备注'
    });
    expect(updateStore).not.toHaveBeenCalled();
    expect(wrapper.emitted('update:modelValue')).toEqual([[false]]);
    expect(wrapper.emitted('saved')).toHaveLength(1);
  });

  it('编辑时回填、锁定编码、提交改动并通知复用页面刷新', async () => {
    const initialStore = {
      storeId: '42',
      storeCode: 'S2',
      storeName: '原门店',
      province: '浙江',
      city: '杭州',
      region: '华东',
      subRegion: '杭州西区',
      address: '原地址',
      status: '0',
      remark: '原备注'
    };
    const wrapper = openEditor(initialStore);
    const code = wrapper.get<HTMLInputElement>('input[placeholder="请输入门店编码"]');
    expect(code.element.value).toBe('S2');
    expect(code.element.disabled).toBe(true);
    await wrapper.get('input[placeholder="请输入地址"]').setValue('新地址');
    await wrapper.get('.dialog-footer .el-button--primary').trigger('click');
    await flushPromises();
    expect(updateStore).toHaveBeenCalledWith({ ...initialStore, address: '新地址' });
    expect(initialStore.address).toBe('原地址');
    expect(addStore).not.toHaveBeenCalled();
    expect(wrapper.emitted('update:modelValue')).toEqual([[false]]);
    expect(wrapper.emitted('saved')).toHaveLength(1);
  });
});
