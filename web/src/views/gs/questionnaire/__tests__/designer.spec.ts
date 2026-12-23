import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus from 'element-plus';
import { getPublishImpact, getQuestionnaire, publishQuestionnaire, saveQuestionnaireDraft, updateQuestionnaire } from '@/api/gs/questionnaire';
import request from '@/utils/request';
import Designer from '../designer.vue';
import { DESIGNER_PATH } from '../designerPath';

vi.mock('@/api/gs/questionnaire', () => ({
  getPublishImpact: vi.fn(), getQuestionnaire: vi.fn(), publishQuestionnaire: vi.fn(), saveQuestionnaireDraft: vi.fn(), updateQuestionnaire: vi.fn()
}));
vi.mock('@/utils/request', () => ({ default: vi.fn() }));
vi.mock('@/utils/permission', () => ({ checkPermi: () => true }));
vi.mock('../../common/tenant', () => ({ isDefaultTenant: () => false }));
vi.mock('../kit/vantStyle', () => ({ mountVantStyle: () => {}, unmountVantStyle: () => {} }));
vi.mock('../kit/TrialPanel.vue', () => ({ default: { props: ['modelValue', 'contract'], template: '<div v-if="modelValue" class="trial">{{ contract[0].title }}</div>' } }));
vi.mock('../kit/designerConfig', () => ({
  buildConfig: () => ({}), buildMenu: () => [], installDesigner: () => {}, designerModules: () => [], registerGsDragRules: () => {}
}));
// 保留真实的规则转换和设计页保存逻辑，用一个可编辑的模块标题代替拖拽画布。
vi.mock('@form-create/vant-designer', async () => {
  const { ref, h } = await import('vue');
  return {
    default: {
      setup(_: unknown, { expose }: Vue.SetupContext) {
        const rules = ref<any[]>([]);
        expose({ setRule: (value: any[]) => (rules.value = value), getRule: () => rules.value, getJson: () => JSON.stringify(rules.value) });
        return () => h('input', {
          class: 'canvas-title', value: rules.value[0]?.props.title,
          onInput: (event: Event) => (rules.value[0].props.title = (event.target as HTMLInputElement).value)
        });
      }
    }
  };
});

const leave = vi.fn();
const confirm = vi.fn();
const immediateRetry = { allowImmediateRetry: true };
const rounds = [
  { roundId: 1, roundName: '第一轮', status: 'running', versionNo: 1, startedCount: 0, submittedCount: 0 },
  { roundId: 2, roundName: '第二轮', status: 'running', versionNo: 1, startedCount: 3, submittedCount: 1 },
  { roundId: 3, roundName: '第三轮', status: 'closing', versionNo: 1, startedCount: 0, submittedCount: 0 }
];
enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
  for (const key of [
    'ref', 'reactive', 'computed', 'getCurrentInstance', 'nextTick', 'watch', 'watchEffect', 'onMounted', 'onActivated', 'onDeactivated', 'onBeforeUnmount'
  ] as const) vi.stubGlobal(key, Vue[key]);
  vi.stubGlobal('useRouter', () => ({}));
  vi.stubGlobal('useRoute', () => ({ path: DESIGNER_PATH, query: { id: '23' } }));
  vi.stubGlobal('onBeforeRouteLeave', leave);
  vi.stubGlobal('onBeforeRouteUpdate', vi.fn());
  vi.stubGlobal('ElMessageBox', { confirm, prompt: async () => ({ value: '新名称' }) });
  vi.mocked(getQuestionnaire).mockResolvedValue({ data: {
    questionnaireId: '23', questionnaireName: '问卷', scoreMode: 'pass_rate', latestVersionNo: 1, trialPassed: true,
    schema: [{ type: 'gsModule', title: '原题组', field: 'm_1', children: [] }]
  } } as any);
  vi.mocked(getPublishImpact).mockResolvedValue({ data: { rounds } } as any);
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

async function openDesigner() {
  const wrapper = mount(Designer, {
    global: {
      plugins: [ElementPlus],
      directives: { hasPermi: () => {} },
      config: { globalProperties: { $modal: { msgSuccess: vi.fn() } } },
      stubs: {
        InfoFilled: true,
        ElSelect: true,
        ElDialog: { props: ['modelValue', 'title'], template: '<section v-if="modelValue">{{ title }}<slot /><slot name="footer" /></section>' }
      }
    }
  });
  await flushPromises();
  const edit = (title: string) => wrapper.get('.canvas-title').setValue(title);
  const click = async (label: string) => {
    await wrapper.findAll('button').find(b => b.text().replace(/\s/g, '') === label)!.trigger('click');
    await flushPromises();
  };
  return { wrapper, edit, click };
}

describe('问卷草稿与发布', () => {
  it('未修改不写入，连续修改只保存最终值，不自动发版', async () => {
    const { wrapper, edit } = await openDesigner();
    await vi.advanceTimersByTimeAsync(2000);
    expect(saveQuestionnaireDraft).not.toHaveBeenCalled();
    await edit('甲');
    await vi.advanceTimersByTimeAsync(1000);
    await edit('乙');
    await vi.advanceTimersByTimeAsync(1600);
    expect(saveQuestionnaireDraft).toHaveBeenCalledTimes(1);
    expect(saveQuestionnaireDraft).toHaveBeenCalledWith('23', [expect.objectContaining({ title: '乙' })], true, immediateRetry);
    expect(wrapper.text()).toContain('草稿已自动保存');
    expect(wrapper.text()).toContain('草稿未试填');
    expect(publishQuestionnaire).not.toHaveBeenCalled();
  });

  it('自动保存未返回时继续编辑并试填，先等待旧请求，再保存最新内容', async () => {
    const { wrapper, edit, click } = await openDesigner();
    let finish!: (value: any) => void;
    vi.mocked(saveQuestionnaireDraft).mockReturnValueOnce(new Promise(resolve => (finish = resolve)));
    await edit('第一版');
    await vi.advanceTimersByTimeAsync(1600);
    await edit('第二版');
    await click('试填');
    expect(saveQuestionnaireDraft).toHaveBeenCalledTimes(1);
    expect(wrapper.find('.trial').exists()).toBe(false);
    finish({});
    await flushPromises();
    expect(saveQuestionnaireDraft).toHaveBeenLastCalledWith('23', [expect.objectContaining({ title: '第二版' })], false, immediateRetry);
    expect(wrapper.get('.trial').text()).toBe('第二版');
    await vi.advanceTimersByTimeAsync(3000);
    expect(saveQuestionnaireDraft).toHaveBeenCalledTimes(2);
  });

  it('改名自动保存，保留试填且不重写结构', async () => {
    const { wrapper } = await openDesigner();
    await wrapper.get('[aria-label="修改问卷名称"]').trigger('click');
    await flushPromises();
    await vi.advanceTimersByTimeAsync(1600);
    expect(updateQuestionnaire).toHaveBeenCalledWith(expect.objectContaining({ questionnaireName: '新名称' }), true, immediateRetry);
    expect(saveQuestionnaireDraft).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('草稿已试填');
  });

  it('自动保存失败保留画布并拦截离开，手动重试成功后可离开', async () => {
    const { wrapper, edit, click } = await openDesigner();
    vi.mocked(saveQuestionnaireDraft).mockRejectedValueOnce(new Error('断网'));
    await edit('保留内容');
    await vi.advanceTimersByTimeAsync(1500);
    expect(wrapper.text()).toContain('断网');
    expect(saveQuestionnaireDraft).toHaveBeenCalledTimes(1);
    confirm.mockRejectedValueOnce('cancel');
    const guard = leave.mock.calls[0][0];
    expect(await guard()).toBe(false);
    await click('保存草稿');
    expect(saveQuestionnaireDraft).toHaveBeenLastCalledWith('23', [expect.objectContaining({ title: '保留内容' })], false, immediateRetry);
    expect(await guard()).toBe(true);
    expect(confirm).toHaveBeenCalledTimes(1);
  });

  it('改名自动保存断网后可立即用相同内容手动重试', async () => {
    const { wrapper, click } = await openDesigner();
    vi.mocked(updateQuestionnaire).mockRejectedValueOnce(new Error('Network Error'));
    await wrapper.get('[aria-label="修改问卷名称"]').trigger('click');
    await flushPromises();
    await vi.advanceTimersByTimeAsync(1500);
    expect(wrapper.text()).toContain('Network Error');
    expect(updateQuestionnaire).toHaveBeenCalledTimes(1);
    await click('保存草稿');
    const metadata = { questionnaireId: '23', questionnaireName: '新名称', scoreMode: 'pass_rate' };
    expect(updateQuestionnaire).toHaveBeenNthCalledWith(1, metadata, true, immediateRetry);
    expect(updateQuestionnaire).toHaveBeenNthCalledWith(2, metadata, false, immediateRetry);
    expect(wrapper.text()).not.toContain('Network Error');
    expect(wrapper.text()).toContain('草稿已试填');
    expect(saveQuestionnaireDraft).not.toHaveBeenCalled();
  });

  it('草稿与问卷信息接口仅在显式请求时允许立即重试', async () => {
    const api = await vi.importActual<typeof import('@/api/gs/questionnaire')>('@/api/gs/questionnaire');
    const metadata = { questionnaireId: '23', questionnaireName: '新名称', scoreMode: 'pass_rate' };
    api.updateQuestionnaire(metadata);
    expect(request).toHaveBeenLastCalledWith(expect.objectContaining({ headers: undefined }));
    api.updateQuestionnaire(metadata, true, immediateRetry);
    expect(request).toHaveBeenLastCalledWith(expect.objectContaining({ headers: { repeatSubmit: false, silentError: true } }));
    api.updateQuestionnaire(metadata, false, immediateRetry);
    expect(request).toHaveBeenLastCalledWith(expect.objectContaining({ headers: { repeatSubmit: false } }));
    api.saveQuestionnaireDraft('23', [], false, immediateRetry);
    expect(request).toHaveBeenLastCalledWith(expect.objectContaining({ headers: { repeatSubmit: false } }));
  });

  it('确认前刷新轮次，展示输入名称与服务端最终重查的切换结果', async () => {
    const { wrapper, click } = await openDesigner();
    expect(wrapper.text()).toContain('预计 1 轮切换新版，2 轮沿用原版');
    expect(wrapper.text()).toContain('已有人员填写的轮次不受本次修改影响，新版从下一轮使用');
    await click('发布');
    expect(getPublishImpact).toHaveBeenCalledTimes(2);
    expect(wrapper.text()).toContain('已开始 3 人，其中已提交 1 人');
    expect(wrapper.findAll('.rounds li')[2].text()).toContain('沿用 v1');
    await wrapper.get('section input').setValue('  冬季修订  ');
    vi.mocked(publishQuestionnaire).mockResolvedValue({ data: {
      versionNo: 2, rounds: [{ ...rounds[0], startedCount: 1 }, rounds[1], rounds[2]]
    } } as any);
    await click('确认发布');
    expect(publishQuestionnaire).toHaveBeenCalledWith('23', '冬季修订');
    expect(wrapper.text()).toContain('已发布 v2 · 冬季修订');
    expect(wrapper.findAll('.rounds li')[0].text()).toContain('沿用 v1');
  });
});
