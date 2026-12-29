import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils';
import * as Vue from 'vue';
import ElementPlus, { ElSelect } from 'element-plus';
import { listReviewRoundOptions, listReviewTasks, releaseBatch } from '@/api/gs/review';
import QcPage from '../qc.vue';

vi.mock('@/api/gs/review', () => ({
  listReviewRoundOptions: vi.fn(),
  listReviewTasks: vi.fn(),
  releaseBatch: vi.fn()
}));
vi.mock('@/utils/permission', () => ({ checkPermi: () => true }));
vi.mock('../../common/tenant', () => ({ isDefaultTenant: () => false, BRAND_TENANT_TIP_ROUND: '' }));
vi.mock('../components/ReviewDetail.vue', () => ({ default: { template: '<div />' } }));

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  for (const name of ['getCurrentInstance', 'ref', 'reactive', 'computed', 'onMounted'] as const) vi.stubGlobal(name, Vue[name]);
});
afterEach(() => vi.unstubAllGlobals());

describe('QC 放行范围', () => {
  it('按整轮查询三类数量，筛选抽中时批量放行仍使用整轮未抽中范围', async () => {
    vi.mocked(listReviewRoundOptions).mockResolvedValue({ rows: [{ roundId: 'r1', roundName: '第一轮' }], total: 1 } as any);
    vi.mocked(listReviewTasks).mockImplementation(
      async (query) =>
        ({
          rows: [],
          total: query.qcSampled === true ? 7 : query.qcSampled === false ? 32 : 39
        }) as any
    );
    vi.mocked(releaseBatch).mockResolvedValue({ data: { released: 30, skippedSampled: 7, failed: 2, remaining: 2 } } as any);
    const confirm = vi.fn().mockResolvedValue(true);
    const msgSuccess = vi.fn();
    const wrapper = mount(QcPage, {
      global: {
        plugins: [ElementPlus],
        directives: { hasPermi: () => {} },
        config: { globalProperties: { parseTime: (value: string) => value, $modal: { confirm, msgSuccess, msgWarning: vi.fn() } } },
        stubs: { pagination: true }
      }
    });
    await flushPromises();
    const selector = wrapper.getComponent(ElSelect);
    selector.vm.$emit('update:modelValue', 'r1');
    selector.vm.$emit('change', 'r1');
    await flushPromises();

    expect(wrapper.findAll('.qc-stat strong').map((item) => item.text())).toEqual(['39', '7', '32']);
    expect(listReviewTasks).toHaveBeenCalledWith({ roundId: 'r1', status: 'qc', pageNum: 1, pageSize: 1, qcSampled: false });
    await wrapper.findAll('.qc-stat')[1].trigger('click');
    await flushPromises();
    expect(listReviewTasks).toHaveBeenLastCalledWith({ roundId: 'r1', status: 'qc', pageNum: 1, pageSize: 20, qcSampled: true });
    const batch = wrapper.findAll('button').find((button) => button.text().includes('批量放行未抽中'))!;
    expect(batch.text()).toContain('32');
    await batch.trigger('click');
    await flushPromises();
    expect(confirm).toHaveBeenCalledWith(expect.stringContaining('32'));
    expect(releaseBatch).toHaveBeenCalledExactlyOnceWith('r1');
    expect(msgSuccess).toHaveBeenCalledWith(expect.stringContaining('剩余 2 未处理'));
  });
});
