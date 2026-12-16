import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus, { ElSelect } from 'element-plus';
import {
  fetchAttachmentBlob,
  getReviewDraft,
  getReviewTask,
  listReviewSubmissions,
  passReview,
  releaseReview,
  returnReview,
  saveJudgements
} from '@/api/gs/review';
import type { ReviewSubmission } from '@/api/gs/review/types';
import ReviewDetail from '../components/ReviewDetail.vue';

vi.mock('@/api/gs/review', () => ({
  fetchAttachmentBlob: vi.fn(),
  getReviewDraft: vi.fn(),
  getReviewTask: vi.fn(),
  listReviewSubmissions: vi.fn(),
  passReview: vi.fn(),
  releaseReview: vi.fn(),
  returnReview: vi.fn(),
  saveJudgements: vi.fn()
}));

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  for (const name of ['getCurrentInstance', 'ref', 'reactive', 'computed', 'watch', 'onBeforeUnmount'] as const) vi.stubGlobal(name, Vue[name]);
});
afterEach(() => vi.unstubAllGlobals());

const detail = {
  task: { taskId: 'task-a', storeCode: 'A-01', storeName: '示例店', visitorName: '甲', status: 'released', submitCount: 2 },
  steps: [],
  currentStep: null,
  returnTargets: [],
  modules: [],
  questions: [],
  missing: []
};

function submission(overrides: Partial<ReviewSubmission>): ReviewSubmission {
  return {
    sheetId: 'sheet-a',
    visitorId: 'visitor-a',
    visitorName: '甲',
    versionId: 'q-v1',
    submitNo: 1,
    submittedAt: '2026-12-15 10:00:00',
    available: true,
    answers: [],
    attachments: [],
    ...overrides
  };
}

async function openDetail(draft = false) {
  vi.mocked(getReviewTask).mockResolvedValue({ data: detail } as any);
  vi.mocked(getReviewDraft).mockResolvedValue({ data: detail } as any);
  const wrapper = mount(ReviewDetail, {
    props: { taskId: 'task-a', draft },
    global: {
      plugins: [ElementPlus],
      directives: { hasPermi: () => {} },
      config: { globalProperties: { parseTime: (a: string) => a } },
      stubs: {
        ElDialog: {
          props: { modelValue: Boolean, title: String },
          template: '<section v-if="modelValue" class="test-dialog"><h2>{{ title }}</h2><slot /><slot name="footer" /></section>'
        }
      }
    }
  });
  await flushPromises();
  return wrapper;
}

describe('审核详情提交历史', () => {
  it('按访问员和次数切换两版原文、附件、退回信息与空档，历史只读', async () => {
    const createObjectURL = vi.fn(() => 'blob:photo-one');
    const revokeObjectURL = vi.fn();
    vi.stubGlobal('URL', class extends URL {
      static createObjectURL = createObjectURL;
      static revokeObjectURL = revokeObjectURL;
    });
    vi.mocked(fetchAttachmentBlob).mockResolvedValue(new Blob(['photo']));
    vi.mocked(listReviewSubmissions).mockResolvedValue({
      data: [
        submission({
          answers: [{ questionKey: 'wait', title: '等候情况', value: '等了三分钟' }],
          returnedAt: '2026-12-15 10:10:00',
          returnReason: '门头照片不清楚',
          attachments: [{
            attachmentId: 'photo-a', questionKey: 'front', fileName: '首版门头.jpg', contentType: 'image/jpeg',
            fileSize: 50, previewUrl: '/gs/review/attachments/photo-a/content'
          }]
        }),
        submission({
          submitNo: 2,
          submittedAt: '2026-12-15 11:00:00',
          answers: [{ questionKey: 'wait', title: '等候情况', value: '三分钟后有员工接待' }],
          attachments: [{
            attachmentId: 'photo-b', questionKey: 'front', fileName: '第二版门头.jpg', contentType: 'image/jpeg',
            fileSize: 60, previewUrl: null, cleared: true
          }]
        }),
        submission({
          sheetId: 'sheet-b', visitorId: 'visitor-b', visitorName: '乙',
          submittedAt: null, returnedAt: '2026-12-14 11:00:00', returnReason: '旧退回原因', available: false
        })
      ]
    } as any);

    const wrapper = await openDetail();
    expect(listReviewSubmissions).not.toHaveBeenCalled();
    const click = async (label: string) => {
      const button = wrapper.findAll('button').find((element) => element.text() === label);
      expect(button).toBeDefined();
      await button!.trigger('click');
      await flushPromises();
    };
    await click('提交历史');
    const dialog = wrapper.get('.test-dialog');
    const key = async (value: string) => {
      dialog.getComponent(ElSelect).vm.$emit('update:modelValue', value);
      await flushPromises();
    };

    expect(listReviewSubmissions).toHaveBeenCalledExactlyOnceWith('task-a');
    expect(dialog.text()).toContain('三分钟后有员工接待');
    expect(dialog.text()).toContain('第二版门头.jpg');
    expect(dialog.text()).toContain('附件已清理');
    expect(fetchAttachmentBlob).not.toHaveBeenCalled();

    await key('sheet-a:1');
    expect(dialog.text()).toContain('等了三分钟');
    expect(dialog.text()).toContain('首版门头.jpg');
    expect(dialog.text()).toContain('2026-12-15 10:10:00');
    expect(dialog.text()).toContain('门头照片不清楚');
    expect(dialog.text()).not.toContain('第二版门头.jpg');
    await click('预览附件');
    expect(fetchAttachmentBlob).toHaveBeenCalledExactlyOnceWith('/gs/review/attachments/photo-a/content', true);
    expect(dialog.get('img').attributes('src')).toBe('blob:photo-one');

    await key('sheet-b:1');
    expect(dialog.text()).toContain('乙');
    expect(dialog.text()).toContain('该次未留存原文');
    expect(dialog.text()).toContain('旧退回原因');
    expect(dialog.text()).not.toContain('等了三分钟');
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:photo-one');
    for (const write of [saveJudgements, passReview, returnReview, releaseReview]) expect(write).not.toHaveBeenCalled();
  });

  it('草稿详情不显示历史入口，也不发历史查询', async () => {
    const wrapper = await openDetail(true);
    expect(wrapper.text()).not.toContain('提交历史');
    expect(getReviewDraft).toHaveBeenCalledExactlyOnceWith('task-a');
    expect(listReviewSubmissions).not.toHaveBeenCalled();
  });
});
