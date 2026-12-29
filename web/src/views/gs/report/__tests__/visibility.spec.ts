import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus from 'element-plus';
import { useUserStore } from '@/store/modules/user';
import { checkPermi } from '@/utils/permission';
import Report from '../index.vue';

vi.mock('@/store/modules/user', () => ({ useUserStore: vi.fn() }));
vi.mock('@/store/modules/dynamicTenant', () => ({ useDynamicTenantStore: () => ({ tenantId: '123456' }) }));
vi.mock('@/utils/permission', () => ({ checkPermi: vi.fn() }));
vi.mock('@/api/gs/appeal', () => ({ submitAppeal: vi.fn() }));
vi.mock('../components/ReportFiles.vue', () => ({ default: { template: '<div />' } }));
// 即使旧版接口返回了上传文件，客户页也不能出现对应的列和页签。
vi.mock('@/api/gs/report', () => ({
  REPORT_EXPORT_TASKS: '',
  listReportRounds: async () => ({ data: [{ roundId: 1, roundName: '十二月巡检' }] }),
  listReportTasks: async () => ({ rows: [{ taskId: 2, storeName: '长宁店', publishedFileCount: 1 }], total: 1 }),
  getReportDetail: async () => ({ data: {
    storeName: '长宁店', versionNo: 1, versions: [{ versionNo: 1 }], modules: [
      { moduleKey: 'a', title: '环境', score: 80, questions: [{ questionKey: '1', title: '门店清洁', answerText: '清洁', score: 8, maxScore: 10 }] },
      { moduleKey: 'b', title: '服务', skipped: true, questions: [{ questionKey: '2', title: '服务问候', skipped: true }] }
    ],
    files: [{ fileName: '内部报告.pdf', versionNo: 1 }], appeal: { canAppeal: true }
  } })
}));

enableAutoUnmount(afterEach);
afterEach(() => { vi.unstubAllGlobals(); });
beforeEach(() => {
  for (const name of ['computed', 'getCurrentInstance', 'onMounted', 'onBeforeUnmount', 'reactive', 'ref', 'watch'] as const) {
    vi.stubGlobal(name, Vue[name]);
  }
  vi.stubGlobal('useRouter', () => ({}));
});

it.each([
  ['客户', '123456', false, ['报告内容']],
  ['客户误配上传权限', '123456', true, ['报告内容']],
  ['内部员工', '000000', false, ['报告内容', '上传的报告（1）']],
  ['报告管理员', '000000', true, ['报告内容', '上传的报告（1）', '上传报告']]
] as const)('%s 的门店报告列表和详情使用同一登录身份', async (_, tenantId, manage, tabs) => {
  vi.mocked(useUserStore).mockReturnValue({ tenantId } as ReturnType<typeof useUserStore>);
  vi.mocked(checkPermi).mockImplementation((codes) => !codes.includes('gs:reportFile:list') || manage);
  const wrapper = mount(Report, {
    global: {
      plugins: [ElementPlus],
      config: { globalProperties: { parseTime: () => '' } },
      directives: { hasPermi: () => {} },
      stubs: {
        Pagination: true,
        ElDrawer: { props: ['modelValue'], template: '<section v-if="modelValue"><slot /></section>' }
      }
    }
  });
  await flushPromises();
  expect(wrapper.get('thead').text().includes('上传报告')).toBe(tenantId === '000000');
  await wrapper.get('tbody tr').trigger('click');
  await flushPromises();
  expect(wrapper.findAll('[role="tab"]').map(tab => tab.text())).toEqual(tabs);
  expect(wrapper.get('.report-detail').text()).toContain('发起申诉');
  expect(wrapper.get('.module-directory').text()).toContain('环境');
  expect(wrapper.get('.report-content').text()).toContain('得分 8 / 10');
  const skippedModule = wrapper.get('[data-module="b"]');
  const scrollIntoView = vi.fn();
  Object.defineProperty(skippedModule.element, 'scrollIntoView', { value: scrollIntoView });
  await wrapper.findAll('.module-link')[1].trigger('click');
  await flushPromises();
  expect(scrollIntoView).toHaveBeenCalledWith({ block: 'start' });
  expect(skippedModule.get('[role="button"]').attributes('aria-expanded')).toBe('true');
  if (tenantId !== '000000') expect(wrapper.text()).not.toContain('内部报告.pdf');
});
