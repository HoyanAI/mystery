import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import * as Vue from 'vue';
import { fetchAttachmentBlob, getReviewDraft, getReviewTask, listReviewSubmissions } from '@/api/gs/review';
import { getTask, listTask } from '@/api/gs/task';
import auth from '@/plugins/auth';
import TaskPage from '../index.vue';

vi.mock('@/api/gs/task', () => ({
  listTask: vi.fn(),
  getTask: vi.fn(),
  adjustTaskPrice: vi.fn(),
  approvePrice: vi.fn(),
  rejectPrice: vi.fn(),
  cancelTask: vi.fn(),
  withdrawTask: vi.fn()
}));
vi.mock('@/api/gs/round', () => ({ listRound: async () => ({ rows: [] }) }));
vi.mock('@/api/gs/review', () => ({
  getReviewDraft: vi.fn(),
  getReviewTask: vi.fn(),
  listReviewSubmissions: vi.fn(),
  fetchAttachmentBlob: vi.fn(),
  passReview: vi.fn(),
  releaseReview: vi.fn(),
  returnReview: vi.fn(),
  saveJudgements: vi.fn()
}));
vi.mock('@/plugins/auth', () => ({ default: { hasPermiAnd: vi.fn() } }));
vi.mock('../../common/tenant', () => ({ isDefaultTenant: () => false }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

let unmount: (() => void) | undefined;
beforeEach(() => {
  vi.resetAllMocks();
  for (const name of ['getCurrentInstance', 'ref', 'reactive', 'computed', 'watch', 'onMounted', 'onBeforeUnmount'] as const) {
    vi.stubGlobal(name, Vue[name]);
  }
  vi.stubGlobal('URL', class extends URL {
    static createObjectURL = () => 'blob:storefront';
    static revokeObjectURL = () => undefined;
  });
});
afterEach(() => {
  unmount?.();
  unmount = undefined;
  vi.unstubAllGlobals();
});

const task = { taskId: 'T1', status: 'doing', storeName: '甲店', storeCode: 'A01', priceAdjusts: [], auditLogs: [] };
const draftData = {
  task,
  // 即便响应意外带了审核步骤，草稿视图也不显示审核控件。
  currentStep: 'ck1',
  steps: [{ key: 'ck1', name: '评分' }],
  returnTargets: [],
  isQcStep: false,
  modules: [{ moduleKey: 'm1', title: '到店' }],
  questions: [{
    questionKey: 'photo',
    moduleKey: 'm1',
    title: '门头照片',
    kind: 'image',
    attachments: [{ attachmentId: 'F1', fileName: '门头.png', contentType: 'image/png', previewUrl: '/gs/review/attachments/F1/content' }]
  }, {
    questionKey: 'text',
    moduleKey: 'm1',
    kind: 'text',
    title: '未填写的观察正文'
  }],
  missing: []
};

async function mountTask(canQueryReview: boolean, taskStatus = task.status) {
  vi.mocked(auth.hasPermiAnd).mockImplementation((codes) => canQueryReview && codes.includes('gs:review:query'));
  const row = { ...task, status: taskStatus };
  vi.mocked(listTask).mockResolvedValue({ rows: [row], total: 1 } as any);
  vi.mocked(getTask).mockResolvedValue({ data: row } as any);
  const wrapper = mount(TaskPage, {
    global: {
      plugins: [ElementPlus],
      directives: { hasPermi: () => {} },
      config: { globalProperties: { animate: { searchAnimate: {} }, parseTime: () => '' } },
      stubs: {
        ElDrawer: {
          props: { modelValue: Boolean },
          template: '<section v-if="modelValue"><slot /></section>'
        },
        ElDialog: true,
        ElImage: { props: ['src'], template: '<img :src="src" />' },
        Pagination: true,
        RightToolbar: true
      }
    }
  });
  unmount = () => wrapper.unmount();
  await flushPromises();
  const button = (text: string) => wrapper.findAll('button').find((btn) => btn.text().trim() === text);
  const click = async (text: string) => {
    await button(text)!.trigger('click');
    await flushPromises();
  };
  await click('详情');
  return { wrapper, button, click };
}

describe('单店任务查看草稿', () => {
  it('具备两项查询权的员工能查看授权门头原图，页面只有已保存内容且没有审核操作', async () => {
    vi.mocked(getReviewDraft).mockResolvedValue({ data: draftData } as any);
    vi.mocked(fetchAttachmentBlob).mockResolvedValue(new Blob([], { type: 'image/png' }));
    const { wrapper, button, click } = await mountTask(true);
    expect(getReviewDraft).not.toHaveBeenCalled();
    await click('查看草稿');
    expect(auth.hasPermiAnd).toHaveBeenCalledWith(['gs:task:query', 'gs:review:query']);
    expect(getReviewDraft).toHaveBeenCalledExactlyOnceWith('T1');
    expect(fetchAttachmentBlob).toHaveBeenCalledExactlyOnceWith('/gs/review/attachments/F1/content');
    expect(wrapper.get('img[src="blob:storefront"]').exists()).toBe(true);
    expect(wrapper.text()).toContain('门头照片');
    expect(wrapper.text()).not.toContain('未填写的观察正文');
    expect(wrapper.text()).not.toContain('最终值与得分');
    for (const action of ['保存判定', '退回', '放行', '修改答案']) expect(button(action)).toBeUndefined();
    expect(getReviewTask).not.toHaveBeenCalled();
  });

  it('只拥有任务查询权时没有草稿入口，也不会请求审核详情', async () => {
    const { button } = await mountTask(false);
    expect(button('查看草稿')).toBeUndefined();
    expect(button('查看提交历史')).toBeUndefined();
    expect(getReviewDraft).not.toHaveBeenCalled();
    expect(getReviewTask).not.toHaveBeenCalled();
    expect(listReviewSubmissions).not.toHaveBeenCalled();
  });

  it('已取消任务没有草稿入口，获准员工仍可查看先前的提交', async () => {
    vi.mocked(listReviewSubmissions).mockResolvedValue({ data: [{
      sheetId: 'S1', visitorId: 'V1', visitorName: '原访问员', versionId: 'Q1', submitNo: 1, available: false, answers: [], attachments: []
    }] } as any);
    const { wrapper, button, click } = await mountTask(true, 'cancelled');
    expect(button('查看草稿')).toBeUndefined();
    expect(listReviewSubmissions).not.toHaveBeenCalled();

    await click('查看提交历史');
    expect(listReviewSubmissions).toHaveBeenCalledExactlyOnceWith('T1');
    expect(wrapper.text()).toContain('该次未留存原文');
    expect(getReviewTask).not.toHaveBeenCalled();
  });

  it('没有草稿时展示明确的空态', async () => {
    vi.mocked(getReviewDraft).mockResolvedValue({ data: null } as any);
    const { wrapper, click } = await mountTask(true);
    await click('查看草稿');
    expect(wrapper.text()).toContain('暂无已保存的草稿');
    expect(fetchAttachmentBlob).not.toHaveBeenCalled();
  });
});
