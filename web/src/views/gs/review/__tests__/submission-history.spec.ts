import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus, { ElOption, ElSelect } from 'element-plus';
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
      config: { globalProperties: { parseTime: (a: string) => a, $modal: { confirm: vi.fn().mockResolvedValue(true), msgSuccess: vi.fn() } } },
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
  it('附件题的访问员作答和最终结果均按附件记录显示上传状态', async () => {
    const common = { moduleKey: 'arrival', kind: 'image', score: 0, scoreSource: 'ck', visitor: { value: null }, final: { value: null }, skipped: false };
    const attachment = { attachmentId: 'photo', fileName: '门头.jpg', contentType: 'image/jpeg', fileSize: 50, previewUrl: null };
    vi.mocked(getReviewTask).mockResolvedValueOnce({
      data: {
        ...detail, modules: [{ moduleKey: 'arrival', title: '到店' }],
        questions: [
          { ...common, questionKey: 'uploaded', title: '门头照片', attachments: [attachment] },
          { ...common, questionKey: 'empty', title: '店内照片', attachments: [] },
          { ...common, questionKey: 'cleared', title: '旧照片', attachments: [{ ...attachment, cleared: true }] }
        ]
      }
    } as any);
    const wrapper = await openDetail();
    for (const [key, status] of [
      ['uploaded', '已上传（1 个附件）'],
      ['empty', '未作答'],
      ['cleared', '已上传（1 个附件，1 个已清理）']
    ]) {
      const row = wrapper.get(`#review-${key}`);
      expect(row.get('.visitor-answer').text()).toContain(status);
      expect(row.get('.final-result').text()).toContain(status);
    }
  });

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
    await click('访问员提交历史');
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
    expect(dialog.text()).toContain('退回访问员的原因');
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

  it('CK 直接看到本次退回，能展开此前记录，通过后提醒刷新，重开仅保留历史', async () => {
    const pending = {
      fromStepName: 'QC 终审', toStepName: 'CK 评分', reason: '请复核第 3 题的评分', returnedAt: '2026-12-24 09:55:00', operatorName: '质检甲'
    };
    const returnHistory = [pending, { ...pending, reason: '请核对迎宾话术', returnedAt: '2026-12-24 09:30:00' }];
    const steps = [{ key: 'ck', name: 'CK 评分' }, { key: 'qc', name: 'QC 终审' }];
    vi.mocked(getReviewTask).mockResolvedValueOnce({
      data: { ...detail, steps, currentStep: 'ck', task: { ...detail.task, status: 'scoring', pendingReturn: pending }, returnHistory }
    } as any);
    const wrapper = await openDetail();
    const alert = wrapper.get('.el-alert').text();
    expect(alert).toBe(`退回原因：${pending.reason}`);
    expect(wrapper.text()).toContain('访问员提交次数');
    expect(wrapper.get('summary').text()).toContain('此前的内部退回记录（1 次）');
    await wrapper.get('summary').trigger('click');
    expect(wrapper.get('details').text()).toContain('请核对迎宾话术');
    expect(wrapper.get('details').text()).not.toContain(pending.reason);

    await wrapper.findAll('button').find((button) => button.text().startsWith('通过'))!.trigger('click');
    await flushPromises();
    expect(passReview).toHaveBeenCalledExactlyOnceWith('task-a', 'ck');
    expect(wrapper.emitted('done')).toHaveLength(1);
    vi.mocked(getReviewTask).mockResolvedValueOnce({
      data: { ...detail, steps, currentStep: 'qc', isQcStep: true, task: { ...detail.task, status: 'qc' }, returnHistory }
    } as any);
    const reopened = await openDetail();
    expect(reopened.find('.el-alert').exists()).toBe(false);
    expect(reopened.get('summary').text()).toContain('内部退回记录（2 次）');
    expect(reopened.get('details').text()).toContain(pending.reason);
    expect(reopened.findAll('.return-entry').map((entry) => entry.text())).toEqual(returnHistory.map((row) => row.reason));
    expect(listReviewSubmissions).not.toHaveBeenCalled();
  });

  it('同品牌有评分权限的 CK 可改分、退回或通过，缺少当前步骤权限时只看判定与历史', async () => {
    const pendingReturn = { reason: '核对第 2 题录音' };
    const row = { ...detail.task, status: 'scoring', pendingReturn };
    const data = {
      ...detail, currentStep: 'ck', steps: [{ key: 'ck', name: 'CK 评分' }, { key: 'qc', name: 'QC 终审' }],
      returnHistory: [pendingReturn], modules: [{ moduleKey: 'arrival', title: '到店' }],
      questions: [
        { moduleKey: 'arrival', questionKey: 'note', kind: 'text', scoreSource: 'visitor', visitor: { value: '进店有人接待' } },
        { moduleKey: 'arrival', questionKey: 'audio', kind: 'text', scoreSource: 'ck', needsJudge: true, score: 10, ck: { judged: 8, comment: '问候不完整' } }
      ]
    };
    vi.mocked(getReviewTask).mockResolvedValueOnce({ data: { ...data, task: { ...row, ckReadOnly: false } } } as any);
    const reviewer = await openDetail();
    expect(reviewer.get('.el-alert').text()).toContain(pendingReturn.reason);
    expect(reviewer.text()).toContain('修改答案');
    expect(reviewer.get('.qrow input').attributes('disabled')).toBeUndefined();
    expect(reviewer.get('.footer').text()).toContain('保存判定');
    expect(reviewer.get('.footer').text()).toContain('退回');
    expect(reviewer.get('.footer').text()).toContain('通过（QC 终审）');

    vi.mocked(getReviewTask).mockResolvedValueOnce({ data: { ...data, task: { ...row, ckReadOnly: true } } } as any);
    const other = await openDetail();
    expect(other.find('.el-alert').exists()).toBe(false);
    expect(other.get('.footer').text()).toContain('没有评分权限，仅可查看');
    expect(other.find('.footer button, .qrow input, .qrow button').exists()).toBe(false);
    expect(other.text()).toContain('8 / 10');
    expect(other.text()).toContain('问候不完整');
    expect(other.get('details').text()).toContain(pendingReturn.reason);
    vi.mocked(getReviewTask).mockResolvedValueOnce({
      data: { ...data, currentStep: 'qc', isQcStep: true, task: { ...detail.task, status: 'qc', ckReadOnly: true } }
    } as any);
    const waiting = await openDetail();
    expect(waiting.get('.footer').text()).toContain('当前答卷待 QC 处理');
    expect(waiting.find('.footer button, .qrow input, .qrow button').exists()).toBe(false);
    for (const write of [saveJudgements, passReview, returnReview, releaseReview]) expect(write).not.toHaveBeenCalled();
  });

  it('CK 看到补正重交和原退回原因，保留此前内部退回记录', async () => {
    const pendingReturn = {
      fromStepName: 'CK 评分', toStepName: '访问员', reason: '请补拍门头照片',
      returnedAt: '2026-12-24 09:55:00', operatorName: '评分甲', visitorCorrection: true
    };
    const returnHistory = [{ fromStepName: 'QC 终审', toStepName: 'CK 评分', reason: '此前质检退回原因' }];
    vi.mocked(getReviewTask).mockResolvedValueOnce({
      data: {
        ...detail, currentStep: 'ck', returnHistory,
        task: { ...detail.task, status: 'rescoring', pendingReturn, returnReason: pendingReturn.reason }
      }
    } as any);
    const wrapper = await openDetail();
    expect(wrapper.get('.el-alert').text()).toBe('待重评 · 原退回原因：请补拍门头照片');
    expect(wrapper.get('.footer').text()).toContain('通过');
    expect(wrapper.findAll('.return-reason').map((reason) => reason.text())).toEqual([
      '待重评 · 原退回原因：请补拍门头照片', '此前质检退回原因'
    ]);
    expect(wrapper.text()).not.toContain(pendingReturn.returnedAt);
    expect(wrapper.text()).not.toContain(pendingReturn.operatorName);
  });

  it.each(['visitor', 'ck'])('QC 退回到 %s 时，仅访问员补正需要勾选原路径题目', async (target) => {
    const steps = [{ key: 'ck', name: 'CK 评分' }, { key: 'qc', name: 'QC 终审' }];
    const common = { moduleKey: 'arrival', score: 0, scoreSource: 'visitor', kind: 'text', skipped: false };
    const questions = [
      { ...common, questionKey: 'note', title: '进店感受', visitorVisible: true, skipped: true },
      { ...common, questionKey: 'photo', title: '门头照片', kind: 'image', visitorVisible: true },
      { ...common, questionKey: 'hidden', title: '内部题', visitorVisible: false, hiddenFromVisitor: true },
      { ...common, questionKey: 'skipped', title: '访问员跳过题', visitorVisible: false }
    ];
    vi.mocked(getReviewTask).mockResolvedValueOnce({
      data: {
        ...detail, steps, currentStep: 'qc', isQcStep: true, task: { ...detail.task, status: 'qc' },
        returnTargets: [{ key: 'visitor', name: '访问员' }, steps[0]], modules: [{ moduleKey: 'arrival', title: '到店' }], questions
      }
    } as any);
    const wrapper = await openDetail();
    await wrapper.findAll('button').find((button) => button.text() === '退回')!.trigger('click');
    const dialog = wrapper.get('.test-dialog');
    const chooseTarget = (value: string) => dialog.getComponent(ElSelect).vm.$emit('update:modelValue', value);
    chooseTarget('visitor');
    await flushPromises();
    const selector = dialog.findAllComponents(ElSelect)[1];
    expect(selector.findAllComponents(ElOption).map((option) => option.props('value'))).toEqual(['note', 'photo']);
    await dialog.get('textarea').setValue('请补充到店记录');
    const confirm = dialog.findAll('button').find((button) => button.text().replace(/\s/g, '') === '确定')!;
    await confirm.trigger('click');
    await flushPromises();
    await vi.waitFor(() => expect(dialog.text()).toContain('请至少选择一道补正题目'));
    expect(returnReview).not.toHaveBeenCalled();
    selector.vm.$emit('update:modelValue', ['note', 'photo']);
    await flushPromises();
    if (target === 'ck') {
      chooseTarget('ck');
      await flushPromises();
      expect(dialog.text()).not.toContain('补正题目');
    }
    await confirm.trigger('click');
    await flushPromises();
    expect(returnReview).toHaveBeenCalledExactlyOnceWith('task-a', 'qc', target, '请补充到店记录', target === 'visitor' ? ['note', 'photo'] : undefined);
    expect(wrapper.emitted('done')).toHaveLength(1);
  });

  it('大纲筛选仅定位题目，判定与题目保持同行且补正记录默认显示此前版本', async () => {
    const q = { moduleKey: 'arrival', kind: 'text', score: 10, scoreSource: 'ck', needsJudge: true, skipped: false };
    vi.mocked(getReviewTask).mockResolvedValueOnce({
      data: {
        ...detail, currentStep: 'ck', task: { ...detail.task, status: 'rescoring' },
        modules: [{ moduleKey: 'arrival', title: '到店' }],
        questions: [
          { ...q, questionKey: 'first', title: '迎宾话术', visitor: { value: '欢迎' }, ck: { judged: 8 } },
          { ...q, questionKey: 'second', title: '门头照片', changedByVisitor: true }
        ],
        missing: ['second']
      }
    } as any);
    vi.mocked(listReviewSubmissions).mockResolvedValue({
      data: [
        submission({ answers: [{ questionKey: 'second', title: '门头照片', value: '此前作答' }] }),
        submission({ submitNo: 2, submittedAt: '2026-12-15 11:00:00', answers: [{ questionKey: 'second', title: '门头照片', value: '补正作答' }] })
      ]
    } as any);
    const wrapper = await openDetail();
    const row = wrapper.get('#review-second');
    expect(row.find('.evidence').text()).toContain('门头照片');
    expect(row.find('.judgement').text()).toContain('CK 判定');
    await wrapper.get('.review-outline input').setValue('门头');
    expect(wrapper.findAll('.outline-question')).toHaveLength(1);
    expect(wrapper.findAll('.qrow')).toHaveLength(2);
    await wrapper.get('.outline-question').trigger('click');
    expect(wrapper.get('#review-second').classes()).toContain('selected');
    await wrapper.findAll('button').find((button) => button.text() === '查看此前提交')!.trigger('click');
    await flushPromises();
    expect(wrapper.get('.test-dialog').text()).toContain('此前作答');
    expect(wrapper.get('.focused-question').text()).toContain('门头照片');
    expect(saveJudgements).not.toHaveBeenCalled();
  });

  it('草稿详情不显示历史入口，也不发历史查询', async () => {
    const wrapper = await openDetail(true);
    expect(wrapper.text()).not.toContain('提交历史');
    expect(getReviewDraft).toHaveBeenCalledExactlyOnceWith('task-a');
    expect(listReviewSubmissions).not.toHaveBeenCalled();
  });
});
