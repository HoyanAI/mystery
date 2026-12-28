import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus from 'element-plus';
import { addBlacklist } from '@/api/gs/blacklist';
import Blacklist from '../index.vue';

vi.mock('@/api/gs/blacklist', () => ({
  listBlacklist: async () => ({ rows: [], total: 0 }),
  addBlacklist: vi.fn()
}));

// 与登录页测试一致，兼容 Node 下的 CJS 默认导出，使用真实表单校验。
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.clearAllMocks();
  for (const name of ['getCurrentInstance', 'ref', 'reactive', 'toRefs', 'onMounted'] as const) vi.stubGlobal(name, Vue[name]);
});
afterEach(() => {
  vi.unstubAllGlobals();
});

const validCard = '11010519491231002x';

async function submit(name: string, card: string, reason: string) {
  const wrapper = mount(Blacklist, {
    global: {
      plugins: [ElementPlus],
      directives: { hasPermi: () => {} },
      config: { globalProperties: { animate: { searchAnimate: {} }, $modal: { msgSuccess: vi.fn() } } },
      stubs: {
        ElDialog: { props: ['modelValue'], template: '<section class="test-dialog" v-if="modelValue"><slot /><slot name="footer" /></section>' },
        ElTable: true,
        RightToolbar: true,
        Pagination: true
      }
    }
  });
  await wrapper.get('.table-actions button').trigger('click');
  const dialog = wrapper.get('.test-dialog');
  await dialog.get('input[placeholder="请输入姓名"]').setValue(name);
  await dialog.get('input[placeholder="请输入 18 位身份证号"]').setValue(card);
  await dialog.get('textarea').setValue(reason);
  await dialog.get('.dialog-footer button.el-button--primary').trigger('click');
  await flushPromises();
  return wrapper;
}

describe('按身份证号拉黑', () => {
  it.each(['', '  林测试  '])('姓名可选，提交时去掉首尾空白 [%s]', async (name) => {
    await submit(name, validCard, '  测试原因  ');
    expect(addBlacklist).toHaveBeenCalledOnce();
    expect(addBlacklist).toHaveBeenCalledWith({ realName: name.trim(), idCard: validCard.toUpperCase(), reason: '测试原因' });
  });

  it.each([
    ['身份证号不能为空', '', '测试原因'],
    ['身份证号格式不正确', '123', '测试原因'],
    ['原因不能为空', validCard, '  ']
  ])('拒绝不完整或无效的输入，提示 %s', async (message, card, reason) => {
    const wrapper = await submit('', card, reason);
    await vi.waitFor(() => expect(wrapper.text()).toContain(message));
    expect(addBlacklist).not.toHaveBeenCalled();
  });
});
