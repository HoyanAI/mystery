<template>
  <div class="list-page">
    <PageHeader v-if="defaultTenant" title="QC 放行" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_ROUND" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard class="filter-card">
        <el-form :inline="true">
          <el-form-item label="轮次">
            <el-select
              v-model="roundId"
              placeholder="请选择轮次"
              clearable
              filterable
              remote
              :remote-method="loadRounds"
              :loading="roundLoading"
              style="width: 260px"
              @change="handleQuery"
            >
              <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
            </el-select>
          </el-form-item>
        </el-form>
      </SurfaceCard>

      <SurfaceCard class="table-card">
        <PageHeader title="QC 放行" :total="total" subtitle="抽中的任务逐个审核后放行，未抽中的可批量放行">
          <template #actions>
            <el-button
              v-hasPermi="['gs:review:release']"
              type="success"
              icon="Select"
              :disabled="!roundId || countsLoading"
              :loading="batching"
              @click="handleBatch"
              >批量放行未抽中（{{ countsLoading ? '—' : counts.unsampled }}）</el-button
            >
          </template>
        </PageHeader>
        <div class="qc-stats" v-loading="countsLoading">
          <button
            v-for="item in stageOptions"
            :key="item.key"
            type="button"
            class="qc-stat"
            :class="{ selected: stage === item.key }"
            :aria-pressed="stage === item.key"
            @click="selectStage(item.key)"
          >
            <span
              >{{ item.label }}<small>{{ item.hint }}</small></span
            >
            <strong>{{ counts[item.key] }}</strong>
          </button>
        </div>
        <p class="batch-scope">批量放行仅处理本轮全部未抽中任务，放行后生成报告与结算条目。</p>
        <el-table v-loading="loading" border :data="list" :empty-text="roundId ? emptyByStage[stage] : '请先选择轮次'" @row-click="openDetail">
          <el-table-column label="门店" min-width="190">
            <template #default="{ row }">
              <div class="store-name">{{ row.storeName }}</div>
              <div class="subtext">{{ row.storeCode }} · {{ row.city || '—' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="承接人" align="center" prop="visitorName" width="100" />
          <el-table-column label="总分" align="right" width="80">
            <template #default="scope">{{ scoreText(scope.row.total) }}</template>
          </el-table-column>
          <el-table-column label="QC 抽中" align="center" width="150">
            <template #default="scope">
              <el-tag :type="scope.row.qcSampled ? 'warning' : 'info'">{{ scope.row.qcSampled ? '抽中，需逐个审核' : '未抽中' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="访问员最近提交" align="center" width="170">
            <template #default="scope">{{ proxy?.parseTime(scope.row.lastSubmitTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="100" align="center" fixed="right">
            <template #default="scope">
              <el-button v-if="canViewDetail" link type="primary" @click.stop="openDetail(scope.row)">{{
                scope.row.qcSampled ? '审核放行' : '查看放行'
              }}</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-pagination">
          <pagination
            v-show="total > 0"
            v-model:page="queryParams.pageNum"
            v-model:limit="queryParams.pageSize"
            :total="total"
            @pagination="getList"
          />
        </div>
      </SurfaceCard>
    </template>

    <el-drawer v-model="drawer.visible" class="review-drawer" :title="drawer.title" size="100%" append-to-body destroy-on-close>
      <ReviewDetail
        v-if="drawer.visible && canViewDetail && drawer.taskId"
        :task-id="drawer.taskId"
        source="QC 放行"
        @close="closeDetail"
        @done="onDone"
      />
    </el-drawer>
  </div>
</template>

<script setup name="GsReviewQc" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import ReviewDetail from './components/ReviewDetail.vue';
import { listReviewRoundOptions, listReviewTasks, releaseBatch } from '@/api/gs/review';
import type { ReviewQuery, ReviewTaskVO } from '@/api/gs/review/types';
import { checkPermi } from '@/utils/permission';
import { useRemoteOptions } from '../common/remoteOptions';
import { ask } from '../common/confirm';
import { BRAND_TENANT_TIP_ROUND, isDefaultTenant } from '../common/tenant';
import { scoreText } from './review';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const defaultTenant = computed(() => isDefaultTenant());
const canViewDetail = computed(() => checkPermi(['gs:review:query']));

const roundId = ref<number | string>();
const list = ref<ReviewTaskVO[]>([]);
const loading = ref(false);
const batching = ref(false);
const total = ref(0);
type Stage = 'all' | 'sampled' | 'unsampled';
const stageOptions: { key: Stage; label: string; hint: string }[] = [
  { key: 'all', label: '全部待放行', hint: '本轮处在 QC 步骤的任务' },
  { key: 'sampled', label: '抽中待审核', hint: '逐店审核后放行' },
  { key: 'unsampled', label: '未抽中待放行', hint: '可批量放行' }
];
const stage = ref<Stage>('all');
const emptyByStage: Record<Stage, string> = {
  all: '本轮暂无待放行任务',
  sampled: '本轮暂无抽中待审核的任务',
  unsampled: '本轮暂无未抽中待放行的任务'
};
const counts = ref<Record<Stage, number>>({ all: 0, sampled: 0, unsampled: 0 });
const countsLoading = ref(false);
let countsSeq = 0;
let listSeq = 0;
const refreshCounts = async () => {
  const seq = ++countsSeq;
  const selectedRound = roundId.value;
  if (!selectedRound || defaultTenant.value) {
    counts.value = { all: 0, sampled: 0, unsampled: 0 };
    countsLoading.value = false;
    return;
  }
  countsLoading.value = true;
  try {
    const base = { roundId: selectedRound, status: 'qc', pageNum: 1, pageSize: 1 };
    const [all, sampled, unsampled] = await Promise.all([
      listReviewTasks(base),
      listReviewTasks({ ...base, qcSampled: true }),
      listReviewTasks({ ...base, qcSampled: false })
    ]);
    if (seq === countsSeq && roundId.value === selectedRound) counts.value = { all: all.total, sampled: sampled.total, unsampled: unsampled.total };
  } finally {
    if (seq === countsSeq) countsLoading.value = false;
  }
};
const selectStage = (value: Stage) => {
  if (stage.value === value) return;
  stage.value = value;
  queryParams.value.pageNum = 1;
  getList();
};
const queryParams = ref<ReviewQuery>({ pageNum: 1, pageSize: 20, status: 'qc' });

const { options: rounds, loading: roundLoading, search: loadRounds } = useRemoteOptions(listReviewRoundOptions, (r) => r.roundId, roundId);

const getList = async () => {
  const seq = ++listSeq;
  if (defaultTenant.value || !roundId.value) {
    list.value = [];
    total.value = 0;
    loading.value = false;
    return;
  }
  const selectedRound = roundId.value;
  loading.value = true;
  try {
    const res = await listReviewTasks({
      ...queryParams.value,
      roundId: selectedRound,
      status: 'qc',
      qcSampled: stage.value === 'all' ? undefined : stage.value === 'sampled'
    });
    if (seq !== listSeq || roundId.value !== selectedRound) return;
    const lastPage = Math.max(1, Math.ceil(res.total / queryParams.value.pageSize));
    if (!res.rows.length && queryParams.value.pageNum > lastPage) {
      queryParams.value.pageNum = lastPage;
      await getList();
      return;
    }
    list.value = res.rows;
    total.value = res.total;
  } finally {
    if (seq === listSeq && roundId.value === selectedRound) loading.value = false;
  }
};
const handleQuery = () => {
  closeDetail();
  stage.value = 'all';
  counts.value = { all: 0, sampled: 0, unsampled: 0 };
  refreshCounts();
  list.value = [];
  total.value = 0;
  queryParams.value.pageNum = 1;
  getList();
};

const handleBatch = async () => {
  if (!roundId.value) return;
  const selectedRound = roundId.value;
  // 将放行的数量：该轮处在 QC 步骤且未抽中的任务数（单独查询，不受分页影响）
  const res = await listReviewTasks({ pageNum: 1, pageSize: 1, roundId: selectedRound, status: 'qc', qcSampled: false });
  if (roundId.value !== selectedRound) return;
  if (!res.total) {
    proxy?.$modal.msgWarning('该轮没有可批量放行的任务');
    await Promise.all([getList(), refreshCounts()]);
    return;
  }
  if (!(await ask(proxy?.$modal.confirm(`将放行 ${res.total} 个未抽中的任务，放行后生成报告与结算条目，不可撤销。确认放行？`)))) return;
  if (roundId.value !== selectedRound) return;
  batching.value = true;
  try {
    const r = await releaseBatch(selectedRound);
    proxy?.$modal.msgSuccess(
      `放行 ${r.data.released}，跳过抽中 ${r.data.skippedSampled}，因缺判定未放行 ${r.data.failed}，剩余 ${r.data.remaining} 未处理${r.data.remaining ? '（可再次批量放行）' : ''}`
    );
    await Promise.all([getList(), refreshCounts()]);
  } finally {
    batching.value = false;
  }
};

const drawer = reactive({ visible: false, taskId: '' as number | string, title: '' });
const openDetail = (row: ReviewTaskVO) => {
  if (!canViewDetail.value) return;
  drawer.title = `QC 放行：${row.storeCode} ${row.storeName}`;
  drawer.taskId = row.taskId;
  drawer.visible = true;
};
const closeDetail = () => {
  drawer.visible = false;
  drawer.taskId = '';
};
const onDone = () => {
  closeDetail();
  getList();
  refreshCounts();
};

onMounted(() => {
  if (!defaultTenant.value) loadRounds();
});
</script>

<style scoped>
.qc-stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}
.qc-stat {
  display: flex;
  justify-content: space-between;
  align-items: center;
  text-align: left;
  gap: var(--space-2);
  padding: var(--space-3);
  border: 1px solid var(--el-border-color);
  border-radius: var(--radius-sm);
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  cursor: pointer;
}
.qc-stat.selected {
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary);
}
.qc-stat small {
  display: block;
  color: var(--el-text-color-secondary);
  margin-top: var(--space-1);
}
.batch-scope {
  margin: 0 0 var(--space-3);
  color: var(--el-text-color-secondary);
  font-size: var(--el-font-size-extra-small);
}
.qc-stat strong {
  font-size: var(--fs-page-title);
}
.store-name {
  font-weight: 600;
}
.subtext {
  color: var(--el-text-color-secondary);
  font-size: var(--el-font-size-extra-small);
}
@media (max-width: 600px) {
  .qc-stats {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
