import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus, { ElSelect } from 'element-plus';
import { addRound, getRound, finishRound, listRound, listRoundExamOptions, listRoundFormProjectOptions, listRoundProjectOptions, updateRound } from '@/api/gs/round';
import { listQuestionnaire, listQuestionnaireVersions } from '@/api/gs/questionnaire';
import { listProject } from '@/api/gs/project';
import { checkPermi } from '@/utils/permission';
import Round from '../index.vue';

vi.mock('@/utils/permission', () => ({ checkPermi: vi.fn() }));
vi.mock('@/api/gs/round', () => ({
  listRound: vi.fn(), listRoundProjectOptions: vi.fn(), listRoundFormProjectOptions: vi.fn(), addRound: vi.fn(), getRound: vi.fn(), updateRound: vi.fn(), finishRound: vi.fn(), listRoundExamOptions: vi.fn(), changeRoundExam: vi.fn()
}));
vi.mock('@/api/gs/project', () => ({ listProject: vi.fn() }));
vi.mock('@/api/gs/questionnaire', () => ({ listQuestionnaire: vi.fn(), listQuestionnaireVersions: vi.fn() }));
vi.mock('@/api/gs/store', () => ({}));
vi.mock('@/utils/request', () => ({ globalHeaders: () => ({}) }));
vi.mock('../../common/tenant', () => ({ isDefaultTenant: () => false }));
vi.mock('async-validator', async (original) => {
  const module = await original<any>();
  return { ...module, default: typeof module.default === 'function' ? module.default : module.default.default };
});

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(checkPermi).mockReturnValue(true);
  vi.mocked(listRoundProjectOptions).mockResolvedValue({ rows: [{ projectId: 'A', projectName: '甲' }], total: 1 });
  vi.mocked(listRoundFormProjectOptions).mockResolvedValue({ rows: [{ projectId: 'A', projectName: '甲' }, { projectId: 'B', projectName: '乙' }], total: 2 });
  vi.mocked(listRoundExamOptions).mockResolvedValue({ data: [] } as any);
  for (const name of ['getCurrentInstance', 'ref', 'reactive', 'toRefs', 'onMounted', 'computed'] as const) vi.stubGlobal(name, Vue[name]);
});
afterEach(() => {
  vi.unstubAllGlobals();
});

const draft = {
  roundId: '1',
  roundName: '原草稿',
  status: 'draft',
  projectId: 'A',
  projectName: '甲',
  questionnaireId: 'A1',
  questionnaireName: '最早问卷',
  versionId: 'v1',
  versionNo: 1,
  startDate: '2026-12-01',
  endDate: '2026-12-31',
  admissionRequired: false
};

async function openDialog(count = 101, action = '修改', versionId = draft.versionId) {
  vi.mocked(listRound).mockResolvedValue({ rows: [{ ...draft, versionId }], total: 1 } as any);
  vi.mocked(listQuestionnaire).mockImplementation(async ({ projectId, pageNum = 1, pageSize = 100 }) => {
    const total = projectId === 'A' ? count : 1;
    const rows = Array.from({ length: total }, (_, i) => ({
      questionnaireId: String(projectId) + (total - i),
      questionnaireName: '问卷' + (total - i)
    }));
    return { rows: rows.slice((pageNum - 1) * pageSize, pageNum * pageSize), total } as any;
  });
  vi.mocked(listQuestionnaireVersions).mockResolvedValue({
    data: [
      { versionId: 'v1', versionNo: 1, status: '0' },
      { versionId: 'v2', versionNo: 2, status: '1' }
    ]
  } as any);
  const { wrapper, click } = await openRoundPage();
  expect(listRoundProjectOptions).toHaveBeenCalledWith({ pageNum: 1, pageSize: 30, keyword: '' });
  expect(listRoundFormProjectOptions).not.toHaveBeenCalled();
  await click(action);
  expect(listRoundFormProjectOptions).toHaveBeenCalledWith({ pageNum: 1, pageSize: 30, keyword: '' });
  expect(listProject).not.toHaveBeenCalled();
  const selects = () => wrapper.get('.dialog').findAllComponents(ElSelect);
  const choose = async (index: number, id: string) => {
    const select = selects()[index];
    select.vm.$emit('update:modelValue', id);
    select.vm.$emit('change', id);
    await flushPromises();
  };
  return { wrapper, click, selects, choose };
}

const project = { projectId: 'A', projectName: '当前项目', status: '0', contractInfo: '', remark: '' };

async function openRoundPage(permissions?: string[], currentProject?: typeof project) {
  const wrapper = mount(Round, {
    props: { project: currentProject },
    global: {
      plugins: [ElementPlus],
      directives: { hasPermi: { mounted: (el, { value }) => { if (permissions && !value.some((code: string) => permissions.includes(code))) el.remove(); } } },
      config: { globalProperties: { animate: { searchAnimate: {} }, parseTime: () => '', $modal: { msgSuccess: vi.fn(), msgWarning: vi.fn(), confirm: async () => true } } },
      stubs: {
        ElDialog: {
          name: 'ElDialog',
          props: { modelValue: Boolean, destroyOnClose: Boolean },
          emits: ['update:modelValue'],
          template: '<section v-if="modelValue" class="dialog"><slot /><slot name="footer" /></section>'
        },
        ElDrawer: true,
        RoundRoster: { props: ['round'], template: '<div data-test="roster">{{ round.roundId }}</div>' },
        ElDropdown: { template: '<div><slot /><slot name="dropdown" /></div>' },
        ElDropdownMenu: { template: '<div><slot /></div>' },
        ElDropdownItem: { template: '<button><slot /></button>' },
        'i-ep-upload-filled': true,
        RightToolbar: true,
        Pagination: true
      }
    }
  });
  const click = async (text: string) => {
    await wrapper
      .findAll('button')
      .find((btn) => btn.text().replace(/\s/g, '') === text)!
      .trigger('click');
    await flushPromises();
  };
  await flushPromises();
  return { wrapper, click };
}

describe('轮次问卷选版', () => {
  it('轮次列表及完结岗位可按关联项目筛选并完结，无需项目列表或轮次表单权限', async () => {
    vi.mocked(listRound).mockResolvedValue({ rows: [{ ...draft, status: 'closing' }], total: 1 } as any);
    const { wrapper, click } = await openRoundPage(['gs:round:list', 'gs:round:status']);
    wrapper.getComponent(ElSelect).vm.$emit('update:modelValue', 'A');
    await click('搜索');
    expect(listRound).toHaveBeenLastCalledWith(expect.objectContaining({ projectId: 'A' }));
    await click('完结');
    expect(finishRound).toHaveBeenCalledWith('1');
    expect(listProject).not.toHaveBeenCalled();
    expect(listRoundFormProjectOptions).not.toHaveBeenCalled();
  });
  it.each([0, 100, 101, 201])('按项目取齐 %i 份启用问卷并回显可用版本', async (count) => {
    const { selects } = await openDialog(count);
    const pages = Math.max(1, Math.ceil(count / 100));
    expect(listQuestionnaire).toHaveBeenCalledTimes(pages);
    for (let i = 1; i <= pages; i++) {
      expect(listQuestionnaire).toHaveBeenNthCalledWith(i, { pageNum: i, pageSize: 100, projectId: 'A', status: '0' });
    }
    expect(selects()[1].props('filterable')).toBe(true);
    expect(selects()[1].props('modelValue')).toBe(count ? 'A1' : undefined);
    expect(selects()[2].props('modelValue')).toBe(count ? 'v1' : undefined);
    expect(listQuestionnaireVersions).toHaveBeenCalledTimes(count ? 1 : 0);
  });

  it('原版本已停用时保留问卷，重新选择后才提交有效版本', async () => {
    const { choose, click, selects } = await openDialog(101, '修改', 'v2');
    expect(selects()[1].props('modelValue')).toBe('A1');
    expect(selects()[2].props('modelValue')).toBeUndefined();
    await choose(2, 'v1');
    await click('确定');
    expect(getRound).not.toHaveBeenCalled();
    expect(updateRound).toHaveBeenCalledWith(expect.objectContaining({ roundId: '1', projectId: 'A', versionId: 'v1' }));
  });

  it('上一个项目的列表迟到，不覆盖新项目', async () => {
    const { choose, selects } = await openDialog(101, '新增');
    let reply!: (value: any) => void;
    vi.mocked(listQuestionnaire).mockReturnValueOnce(new Promise((resolve) => (reply = resolve)));
    await choose(0, 'A');
    await choose(0, 'B');
    reply({ rows: [{ questionnaireId: 'A1', questionnaireName: '旧问卷' }], total: 101 });
    await flushPromises();
    expect(listQuestionnaire).toHaveBeenCalledTimes(2);
    expect(selects()[1].props('loading')).toBe(false);
    expect(
      selects()[1]
        .findAllComponents({ name: 'ElOption' })
        .map((item) => item.props('value'))
    ).toEqual(['B1']);
  });

  it('新增可选末页问卷，旧项目的版本迟到也不会覆盖新选择', async () => {
    const { choose, selects } = await openDialog(101, '新增');
    await choose(0, 'A');
    let reply!: (value: any) => void;
    vi.mocked(listQuestionnaireVersions).mockReturnValueOnce(new Promise((resolve) => (reply = resolve)));
    await choose(1, 'A1');
    await choose(0, 'B');
    await choose(1, 'B1');
    await choose(2, 'v1');
    reply({ data: [] });
    await flushPromises();
    expect(selects().map((item) => item.props('modelValue'))).toEqual(['B', 'B1', 'v1']);
  });

  it('关闭修改弹窗后释放表单，新增不沿用原草稿的初始值和校验结果', async () => {
    const { wrapper, selects, click } = await openDialog();
    const dialog = wrapper.findComponent({ name: 'ElDialog' });
    expect(dialog.props('destroyOnClose')).toBe(true);
    dialog.vm.$emit('update:modelValue', false);
    await flushPromises();
    await click('新增');
    expect(selects().map((item) => item.props('modelValue'))).toEqual([undefined, undefined, undefined]);
    expect(wrapper.get('.dialog').find('.el-form-item__error').exists()).toBe(false);
    expect(updateRound).not.toHaveBeenCalled();
  });

  it('切换项目清空问卷和版本，必填拦截，取消不写草稿，再次新增不带入旧值', async () => {
    const { wrapper, choose, click, selects } = await openDialog();
    await choose(0, 'B');
    expect(selects().map((item) => item.props('modelValue'))).toEqual(['B', undefined, undefined]);
    await click('确定');
    await vi.waitFor(() => expect(wrapper.text()).toContain('请选择问卷版本'));
    await click('取消');
    await click('新增');
    expect(selects().map((item) => item.props('modelValue'))).toEqual([undefined, undefined, undefined]);
    expect(updateRound).not.toHaveBeenCalled();
    expect(addRound).not.toHaveBeenCalled();
  });
});

describe('项目内创建轮次', () => {
  beforeEach(() => {
    vi.mocked(checkPermi).mockReturnValue(true);
    vi.mocked(listRound).mockResolvedValue({ rows: [], total: 0 } as any);
  });

  it('项目不可切换，重置保持范围，只显示启用且已发布的本项目问卷和可用版本', async () => {
    const q = { projectId: 'A', status: '0', latestVersionNo: 1, questionnaireName: '已发布', questionnaireId: 'q' };
    vi.mocked(listQuestionnaire).mockResolvedValue({ rows: [
      q, { ...q, projectId: 'B', questionnaireId: 'other' }, { ...q, status: '1', questionnaireId: 'off' },
      { ...q, latestVersionNo: 0, questionnaireId: 'draft' }
    ], total: 4 } as any);
    vi.mocked(listQuestionnaireVersions).mockResolvedValue({ data: [
      { questionnaireId: 'q', versionId: 'v1', status: '0' }, { questionnaireId: 'q', versionId: 'v2', status: '1' }
    ] } as any);
    const { wrapper, click } = await openRoundPage(undefined, project);
    await click('重置');
    expect(listRound).toHaveBeenLastCalledWith(expect.objectContaining({ projectId: 'A' }));
    await click('创建轮次');
    expect(listRoundProjectOptions).not.toHaveBeenCalled();
    expect(listRoundFormProjectOptions).not.toHaveBeenCalled();
    expect(listQuestionnaire).toHaveBeenCalledWith(expect.objectContaining({ projectId: 'A', status: '0' }));
    expect(wrapper.get('.dialog').text()).toContain('当前项目');
    const [question, version] = wrapper.get('.dialog').findAllComponents(ElSelect);
    const options = (select: typeof question) => select.findAllComponents({ name: 'ElOption' }).map(item => item.props('value'));
    expect(options(question)).toEqual(['q']);
    question.vm.$emit('update:modelValue', 'q');
    question.vm.$emit('change', 'q');
    await flushPromises();
    expect(options(version)).toEqual(['v1']);
  });

  it('已发布但版本全部停用的问卷不可选用', async () => {
    vi.mocked(listQuestionnaire).mockResolvedValue({ rows: [
      { projectId: 'A', status: '0', latestVersionNo: 1, questionnaireName: '无可用版本', questionnaireId: 'q' }
    ], total: 1 } as any);
    vi.mocked(listQuestionnaireVersions).mockResolvedValue({ data: [
      { questionnaireId: 'q', versionId: 'v1', status: '1' }
    ] } as any);
    const { wrapper, click } = await openRoundPage(undefined, project);
    await click('创建轮次');
    const [question, version] = wrapper.get('.dialog').findAllComponents(ElSelect);
    question.vm.$emit('update:modelValue', 'q');
    question.vm.$emit('change', 'q');
    await flushPromises();
    expect(question.props('modelValue')).toBeUndefined();
    expect(version.props('disabled')).toBe(true);
    expect(question.findAllComponents({ name: 'ElOption' })).toHaveLength(0);
    expect(addRound).not.toHaveBeenCalled();
  });

  it.each(['归档', '缺问卷查询权', '缺新增权'])('%s 时不能从项目创建轮次', async (reason) => {
    vi.mocked(checkPermi).mockReturnValue(reason !== '缺问卷查询权');
    const { wrapper } = await openRoundPage(reason === '缺新增权' ? [] : undefined, { ...project, status: reason === '归档' ? '1' : '0' });
    expect(wrapper.text()).not.toContain('创建轮次');
    expect(listQuestionnaire).not.toHaveBeenCalled();
  });
});

describe('创建后按精确轮次打开名单', () => {
  async function createRound(permissions = true, detailFails = false, wrongProject = false, canEdit = true) {
    const { wrapper, click, choose } = await openDialog(1, '新增');
    vi.mocked(checkPermi).mockImplementation((codes) => permissions && (canEdit || !(codes ?? []).includes('gs:round:edit')));
    vi.mocked(addRound).mockResolvedValue({ data: '900000000000001' });
    if (detailFails) vi.mocked(getRound).mockRejectedValue(new Error('详情加载失败'));
    else vi.mocked(getRound).mockResolvedValue({ data: { ...draft, roundId: '900000000000001', projectId: wrongProject ? 'B' : 'A' } } as any);
    await choose(0, 'A');
    await choose(1, 'A1');
    await wrapper.get('.dialog').get('input[placeholder="请输入轮次名称"]').setValue(draft.roundName);
    wrapper.get('.dialog').getComponent({ name: 'ElDatePicker' }).vm.$emit('update:modelValue', [draft.startDate, draft.endDate]);
    await flushPromises();
    await click('确定');
    return wrapper;
  }

  it('同名且新轮次不在列表时，使用新增返回的 ID 打开名单并通知项目', async () => {
    const wrapper = await createRound();
    expect(addRound).toHaveBeenCalledTimes(1);
    expect(getRound).toHaveBeenCalledWith('900000000000001');
    expect(wrapper.get('[data-test="roster"]').text()).toBe('900000000000001');
    expect(wrapper.emitted('created')).toEqual([[expect.objectContaining({ roundId: '900000000000001', projectId: 'A' })]]);
    expect(wrapper.emitted('changed')).toHaveLength(1);
  });

  it('只有名单查询权时仍通知项目，但不自动打开配置名单', async () => {
    const wrapper = await createRound(true, false, false, false);
    expect(wrapper.emitted('created')).toHaveLength(1);
    expect(wrapper.find('[data-test="roster"]').exists()).toBe(false);
    expect(wrapper.emitted('changed')).toHaveLength(1);
  });

  it.each(['加载失败', '项目不匹配', '缺查询权限'])('%s 时创建表单关闭，避免重复建轮', async (reason) => {
    const wrapper = await createRound(reason !== '缺查询权限', reason === '加载失败', reason === '项目不匹配');
    expect(addRound).toHaveBeenCalledTimes(1);
    expect(wrapper.find('.dialog').exists()).toBe(false);
    expect(wrapper.find('[data-test="roster"]').exists()).toBe(false);
    expect(wrapper.emitted('created')).toBeUndefined();
    expect(wrapper.emitted('changed')).toHaveLength(1);
  });
});