<template>
  <div class="app-container p-2">
    <PageHeader title="QC 放行" subtitle="抽中的任务逐个审核后放行，未抽中的可批量放行" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_ROUND" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard tier="lowest" class="filter-card">
        <el-form :inline="true">
          <el-form-item label="轮次">
            <el-select v-model="roundId" placeholder="请选择轮次" clearable filterable remote :remote-method="loadRounds" :loading="roundLoading" style="width: 260px" @change="handleQuery">
              <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button v-hasPermi="['gs:review:release']" type="success" icon="Select" :disabled="!roundId" :loading="batching" @click="handleBatch">批量放行未抽中</el-button>
          </el-form-item>
        </el-form>
      </SurfaceCard>

      <SurfaceCard tier="lowest" no-pad class="table-card">
        <el-table v-loading="loading" border :data="list" empty-text="请选择轮次，或该轮暂无处在 QC 步骤的任务" @row-click="openDetail">
          <el-table-column label="门店编码" align="center" prop="storeCode" width="130" />
          <el-table-column label="门店名称" prop="storeName" show-overflow-tooltip />
          <el-table-column label="城市" align="center" prop="city" width="90" />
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
              <el-button v-if="canViewDetail" link type="primary" @click.stop="openDetail(scope.row)">{{ scope.row.qcSampled ? '审核放行' : '查看放行' }}</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-pagination">
          <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
        </div>
      </SurfaceCard>
    </template>

    <el-drawer v-model="drawer.visible" :title="drawer.title" size="100%" append-to-body destroy-on-close>
      <ReviewDetail v-if="drawer.visible && canViewDetail && drawer.taskId" :task-id="drawer.taskId" @done="onDone" />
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
const queryParams = ref<ReviewQuery>({ pageNum: 1, pageSize: 20, status: 'qc' });

const { options: rounds, loading: roundLoading, search: loadRounds } = useRemoteOptions(listReviewRoundOptions, (r) => r.roundId, roundId);

const getList = async () => {
  if (defaultTenant.value || !roundId.value) {
    list.value = [];
    total.value = 0;
    loading.value = false;
    return;
  }
  const selectedRound = roundId.value;
  loading.value = true;
  try {
    const res = await listReviewTasks({ ...queryParams.value, roundId: selectedRound, status: 'qc' });
    if (roundId.value !== selectedRound) return;
    list.value = res.rows;
    total.value = res.total;
  } finally {
    if (roundId.value === selectedRound) loading.value = false;
  }
};
const handleQuery = () => {
  closeDetail();
  list.value = [];
  total.value = 0;
  queryParams.value.pageNum = 1;
  getList();
};

const handleBatch = async () => {
  if (!roundId.value) return;
  // 将放行的数量：该轮处在 QC 步骤且未抽中的任务数（单独查询，不受分页影响）
  const res = await listReviewTasks({ pageNum: 1, pageSize: 1, roundId: roundId.value, status: 'qc', qcSampled: false });
  if (!res.total) {
    proxy?.$modal.msgWarning('该轮没有可批量放行的任务');
    return;
  }
  if (!(await ask(proxy?.$modal.confirm(`将放行 ${res.total} 个未抽中的任务，放行后生成报告与结算条目，不可撤销。确认放行？`)))) return;
  batching.value = true;
  try {
    const r = await releaseBatch(roundId.value);
    proxy?.$modal.msgSuccess(`放行 ${r.data.released}，跳过抽中 ${r.data.skippedSampled}，因缺判定未放行 ${r.data.failed}，剩余 ${r.data.remaining} 未处理${r.data.remaining ? '（可再次批量放行）' : ''}`);
    await getList();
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
};

onMounted(() => {
  if (!defaultTenant.value) loadRounds();
});
</script>

<style scoped>
.filter-card { margin-bottom: var(--space-4, 16px); }
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-pagination { padding: 0 16px 16px; display: flex; justify-content: flex-end; }
</style>
