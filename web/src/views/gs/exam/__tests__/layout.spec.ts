import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import ElementPlus, { ElUpload } from 'element-plus';
import PaperEditor from '../PaperEditor.vue';
import PaperRecords from '../PaperRecords.vue';
import ProjectPapers from '../ProjectPapers.vue';
import GlobalExam from '../../examGlobal/index.vue';
import { getExamPaper, getExamStats, listExamAttempts, listExamVersions, importExamQuestions, saveExamDraft, listExamPapers } from '@/api/gs/exam';
import modal from '@/plugins/modal';

vi.mock('@/api/gs/exam', () => ({
  listExamPapers: vi.fn(), updateExamPaperStatus: vi.fn(), addExamPaper: vi.fn(), copyExamPaper: vi.fn(), delExamPaper: vi.fn(), getExamPaper: vi.fn(), getExamStats: vi.fn(), listExamAttempts: vi.fn(), listExamVersions: vi.fn(),
  importExamQuestions: vi.fn(), saveExamDraft: vi.fn(), publishExamPaper: vi.fn(),
  resetExamAttempts: vi.fn(), examImportTemplatePath: vi.fn(), fetchExamBlob: vi.fn(), getExamMaterialUrl: vi.fn()
}));
vi.mock('@/api/gs/round', () => ({ listRound: vi.fn().mockResolvedValue({ rows: [] }) }));
vi.mock('@/api/gs/project', () => ({ listProject: vi.fn() }));
vi.mock('vue-router', () => ({ onBeforeRouteLeave: vi.fn() }));
vi.mock('@/utils/permission', () => ({ checkPermi: () => true }));
vi.mock('@/utils/request', () => ({ download: vi.fn() }));
vi.mock('@/utils/ruoyi', () => ({ parseTime: (value: string) => value }));
vi.mock('../materialUpload', () => ({ checkMaterialFile: vi.fn(), uploadMaterial: vi.fn() }));
vi.mock('@/plugins/modal', () => ({ default: { confirm: vi.fn(), msgSuccess: vi.fn(), msgError: vi.fn(), msgWarning: vi.fn() } }));

const question = (key: string, title: string) => ({
  key, title, kind: 'single' as const, score: 1, analysis: '',
  options: [{ value: 'A', label: '正确' }, { value: 'B', label: '错误' }], answer: ['A']
});
const paper = {
  paperId: 'p1', scope: 'global', paperName: '通识试卷', passRate: 80, maxAttempts: 3,
  shuffle: false, reusePassed: false, latestVersionNo: 2, changed: false, status: '0',
  questions: [question('q1', '门店检查'), question('q2', '访问员准入')], materials: []
};
const global = { plugins: [ElementPlus], stubs: { pagination: true }, directives: { hasPermi: () => undefined } };
enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(getExamPaper).mockResolvedValue({ data: paper } as never);
  vi.mocked(listExamPapers).mockResolvedValue({ data: [paper] } as never);
  vi.mocked(listExamAttempts).mockResolvedValue({ rows: [], total: 0 });
  vi.mocked(listExamVersions).mockResolvedValue({ data: [{ versionNo: 2, questionCount: 8, materialCount: 1, passRate: 90, maxAttempts: 2 }, { versionNo: 1 }] } as never);
  vi.mocked(getExamStats).mockResolvedValue({ data: {
    versionNo: 2, visitorCount: 5, passedCount: 3, firstPassCount: 2, submitCount: 10,
    questions: [{ no: 1, key: 'q1', kind: 'single', title: '门店检查', wrongCount: 3 }]
  } } as never);
});

describe('考试双栏编辑', () => {
  it('搜索并切换题目仍保留完整编辑内容，离开走原确认逻辑', async () => {
    const wrapper = mount(PaperEditor, { props: { scope: 'global', paperId: 'p1' }, global });
    await flushPromises();
    const search = wrapper.get('input[placeholder="搜索题号或题干"]');
    await wrapper.get('textarea[placeholder="题干"]').setValue('修改后的门店检查');
    await search.setValue('02');
    expect(wrapper.findAll('.outline-item')).toHaveLength(1);
    await wrapper.get('.outline-item').trigger('click');
    expect((wrapper.get('textarea[placeholder="题干"]').element as HTMLTextAreaElement).value).toBe('访问员准入');
    await wrapper.get('textarea[placeholder="答案解析"]').setValue('修改后的解析');
    await search.setValue('');
    await wrapper.findAll('.outline-item')[0].trigger('click');
    expect((wrapper.get('textarea[placeholder="题干"]').element as HTMLTextAreaElement).value).toBe('修改后的门店检查');
    vi.mocked(modal.confirm).mockRejectedValue(new Error('取消'));
    expect(await wrapper.vm.confirmLeave()).toBe(false);
    vi.mocked(modal.confirm).mockResolvedValue(true as never);
    expect(await wrapper.vm.confirmLeave()).toBe(true);
    await wrapper.findAll('button').find((button) => button.text() === '保存草稿')!.trigger('click');
    await flushPromises();
    expect(saveExamDraft).toHaveBeenCalledWith('global', 'p1', expect.objectContaining({
      questions: [expect.objectContaining({ title: '修改后的门店检查' }), expect.objectContaining({ analysis: '修改后的解析' })]
    }));
  });

  it('Excel 导入追加题目并定位第一道新题，未自动保存', async () => {
    vi.mocked(importExamQuestions).mockResolvedValue({ data: [question('q1', '新题')] } as never);
    const wrapper = mount(PaperEditor, { props: { scope: 'project', paperId: 'p1' }, global });
    await flushPromises();
    const upload = wrapper.findAllComponents(ElUpload).find((component) => component.text().includes('Excel 导题'))!;
    const beforeUpload = upload.props('beforeUpload')!;
    await beforeUpload(new File(['test'], '题库.xlsx') as never);
    await flushPromises();
    expect(wrapper.findAll('.outline-item')).toHaveLength(3);
    expect(wrapper.get('.outline-item.selected').text()).toContain('新题');
    expect(saveExamDraft).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('有未保存的修改');
  });
});

describe('考试记录与错题统计', () => {
  it('通识默认展示记录，统计按版本查询、保留答错率进度条', async () => {
    const wrapper = mount(PaperRecords, { props: { scope: 'global', paperId: 'p1', latestVersionNo: 2 }, global });
    await flushPromises();
    expect(wrapper.get('.el-tabs__item.is-active').text()).toContain('考试记录');
    expect(wrapper.find('.attempt-filters').text()).not.toContain('轮次');
    expect(getExamStats).toHaveBeenCalledWith('global', 'p1', 2);
    await wrapper.findAll('.el-tabs__item').find((item) => item.text() === '错题统计')!.trigger('click');
    await flushPromises();
    expect(wrapper.get('.scope-note').text()).toContain('包含已重置的记录');
    expect(wrapper.get('.rate-cell').text()).toContain('30.0%');
  });
});

describe('通识与项目考试入口', () => {
  it('通识概况取当前发布版本，默认显示记录，返回前提示草稿修改', async () => {
    const wrapper = mount(GlobalExam, { global });
    await flushPromises();
    expect(wrapper.get('.status-summary').text()).toContain('90%');
    expect(wrapper.get('.status-summary').text()).not.toContain('80%');
    expect(wrapper.findComponent(PaperRecords).exists()).toBe(true);
    expect(wrapper.findComponent(PaperEditor).exists()).toBe(false);
    await wrapper.findAll('button').find((button) => button.text().includes('编辑试卷'))!.trigger('click');
    await flushPromises();
    expect(wrapper.findComponent(PaperEditor).exists()).toBe(true);
    await wrapper.get('textarea[placeholder="题干"]').setValue('有未保存的题目');
    vi.mocked(modal.confirm).mockRejectedValue(new Error('取消'));
    await wrapper.findAll('button').find((button) => button.text().includes('返回考试记录'))!.trigger('click');
    await flushPromises();
    expect(wrapper.findComponent(PaperEditor).exists()).toBe(true);
    vi.mocked(modal.confirm).mockResolvedValue(true as never);
    await wrapper.findAll('button').find((button) => button.text().includes('返回考试记录'))!.trigger('click');
    await flushPromises();
    expect(wrapper.findComponent(PaperEditor).exists()).toBe(false);
    expect(wrapper.findComponent(PaperRecords).exists()).toBe(true);
  });

  it('项目试卷在页内编辑，暴露的 confirmLeave 仍阻止放弃未保存内容', async () => {
    const wrapper = mount(ProjectPapers, { props: { project: { projectId: 'pr1', projectName: '项目甲', status: '0' } as never }, global });
    await flushPromises();
    await wrapper.findAll('button').find((button) => button.text() === '编辑')!.trigger('click');
    await flushPromises();
    expect(wrapper.findComponent(PaperEditor).exists()).toBe(true);
    expect(wrapper.text()).toContain('项目甲');
    await wrapper.get('textarea[placeholder="题干"]').setValue('项目待保存内容');
    vi.mocked(modal.confirm).mockRejectedValue(new Error('取消'));
    expect(await wrapper.vm.confirmLeave()).toBe(false);
  });
});
