<template>
  <div class="app-container p-2">
    <PageHeader title="审核工作台" subtitle="逐店查看访问员、AI 与 CK 判定，完成评分、通过或退回" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_ROUND" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard tier="lowest" class="filter-card">
        <el-form ref="queryFormRef" :model="queryParams" :inline="true">
          <el-form-item label="轮次" prop="roundId">
            <el-select v-model="queryParams.roundId" placeholder="全部轮次" clearable filterable remote :remote-method="loadRounds" :loading="roundLoading" style="width: 240px" @change="closeDetail">
              <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态" prop="status">
            <el-select v-model="queryParams.status" placeholder="状态" clearable style="width: 150px">
              <el-option v-if="canViewReturns" label="退回待处理" value="pendingReturn" />
              <el-option label="评分中" value="scoring" />
              <el-option label="待 QC" value="qc" />
            </el-select>
          </el-form-item>
          <el-form-item label="步骤" prop="step">
            <el-input v-model="queryParams.step" placeholder="步骤编码" clearable style="width: 120px" @keyup.enter="handleQuery" />
          </el-form-item>
          <el-form-item label="AI 失败" prop="aiFailed">
            <el-select v-model="queryParams.aiFailed" placeholder="全部" clearable style="width: 100px">
              <el-option label="有" :value="true" />
              <el-option label="无" :value="false" />
            </el-select>
          </el-form-item>
          <el-form-item label="门店编码" prop="storeCode">
            <el-input v-model="queryParams.storeCode" placeholder="请输入门店编码" clearable @keyup.enter="handleQuery" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
            <el-button icon="Refresh" @click="resetQuery()">重置</el-button>
          </el-form-item>
        </el-form>
      </SurfaceCard>

      <SurfaceCard tier="lowest" no-pad class="table-card">
        <el-table v-loading="loading" border :data="list" @row-click="openDetail">
          <el-table-column label="轮次" prop="roundName" min-width="160" show-overflow-tooltip />
          <el-table-column label="门店编码" align="center" prop="storeCode" width="130" />
          <el-table-column label="门店名称" prop="storeName" min-width="150" show-overflow-tooltip />
          <el-table-column label="城市" align="center" prop="city" width="90" />
          <el-table-column label="承接人" align="center" prop="visitorName" width="100" />
          <el-table-column label="状态" align="center" width="124">
            <template #default="scope">
              <el-tag v-if="hasPendingReturn(scope.row)" type="danger">
                {{ scope.row.pendingReturn.visitorCorrection ? '补正待复核' : '退回待处理' }}
              </el-tag>
              <el-tag v-else :type="statusMeta(TASK_STATUS, scope.row.status).type">{{ statusMeta(TASK_STATUS, scope.row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="当前步骤" align="center" prop="currentStepName" width="110" />
          <el-table-column v-if="list.some(hasPendingReturn)" label="退回步骤与原因" min-width="220">
            <template #default="{ row }">
              <template v-if="hasPendingReturn(row)">
                <div class="return-meta">{{ row.pendingReturn.fromStepName }} · {{ proxy?.parseTime(row.pendingReturn.returnedAt) }}</div>
                <el-tooltip :content="row.pendingReturn.reason" placement="top" :show-after="300">
                  <div class="return-reason">{{ row.pendingReturn.reason }}</div>
                </el-tooltip>
              </template>
              <span v-else>—</span>
            </template>
          </el-table-column>
          <el-table-column label="访问员提交次数" align="center" prop="submitCount" width="136" />
          <el-table-column label="待判定" align="center" prop="pendingCount" width="80" />
          <el-table-column label="AI 失败" align="center" width="80">
            <template #default="scope">
              <el-tag v-if="scope.row.aiFailedCount > 0" type="danger">{{ scope.row.aiFailedCount }}</el-tag>
              <span v-else>0</span>
            </template>
          </el-table-column>
          <el-table-column label="总分" align="right" width="80">
            <template #default="scope">{{ scoreText(scope.row.total) }}</template>
          </el-table-column>
          <el-table-column label="QC 抽中" align="center" width="90">
            <template #default="scope">
              <el-tag v-if="scope.row.status === 'qc'" :type="scope.row.qcSampled ? 'warning' : 'info'">{{ scope.row.qcSampled ? '抽中' : '未抽中' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="访问员最近提交" align="center" width="170">
            <template #default="scope">{{ proxy?.parseTime(scope.row.lastSubmitTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90" align="center" fixed="right">
            <template #default="scope">
              <el-button v-if="canViewDetail" link type="primary" @click.stop="openDetail(scope.row)">{{ scope.row.ckReadOnly ? '查看' : '审核' }}</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-pagination">
          <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
        </div>
      </SurfaceCard>
    </template>

    <el-drawer v-model="drawer.visible" :title="drawerTitle" size="100%" append-to-body destroy-on-close>
      <ReviewDetail v-if="drawer.visible && canViewDetail && drawer.taskId" :task-id="drawer.taskId" @loaded="onLoaded" @done="onDone" />
    </el-drawer>
  </div>
</template>

<script setup name="GsReview" lang="ts">
import { onActivated } from 'vue';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import ReviewDetail from './components/ReviewDetail.vue';
import { listReviewRoundOptions, listReviewTasks } from '@/api/gs/review';
import type { ReviewDetail as ReviewDetailData, ReviewQuery, ReviewTaskVO } from '@/api/gs/review/types';
import { checkPermi } from '@/utils/permission';
import { useRemoteOptions } from '../common/remoteOptions';
import { BRAND_TENANT_TIP_ROUND, isDefaultTenant } from '../common/tenant';
import { TASK_STATUS, statusMeta } from '../task/status';
import { scoreText } from './review';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const defaultTenant = computed(() => isDefaultTenant());
const canViewDetail = computed(() => checkPermi(['gs:review:query']));
const canViewReturns = computed(() => checkPermi(['gs:review:judge']));
const hasPendingReturn = (row: ReviewTaskVO) => canViewReturns.value && !row.ckReadOnly && !!row.pendingReturn;
const route = useRoute();

const list = ref<ReviewTaskVO[]>([]);
const loading = ref(false);
const total = ref(0);
const queryFormRef = ref<ElFormInstance>();
const queryParams = ref<ReviewQuery>({ pageNum: 1, pageSize: 10, roundId: undefined, status: '', step: '', aiFailed: undefined, storeCode: '' });

const { options: rounds, loading: roundLoading, search: loadRounds } = useRemoteOptions(
  listReviewRoundOptions, (r) => r.roundId, computed(() => queryParams.value.roundId)
);

const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const params = { ...queryParams.value };
    if (params.status === 'pendingReturn') {
      params.status = canViewReturns.value ? 'scoring' : '';
      if (canViewReturns.value) params.pendingReturn = true;
    }
    const res = await listReviewTasks(params);
    list.value = res.rows;
    total.value = res.total;
  } finally {
    loading.value = false;
  }
};
const handleQuery = () => {
  queryParams.value.pageNum = 1;
  getList();
};
const resetQuery = (pending = false) => {
  queryFormRef.value?.resetFields();
  queryParams.value.status = pending ? 'pendingReturn' : '';
  queryParams.value.roundId = undefined;
  queryParams.value.aiFailed = undefined;
  closeDetail();
  handleQuery();
};

const drawer = reactive({ visible: false, taskId: '' as number | string, title: '' });
const drawerTitle = computed(() => drawer.title || '审核');
const openDetail = (row: ReviewTaskVO) => {
  if (!canViewDetail.value) return;
  drawer.title = `${row.ckReadOnly ? '查看' : '审核'}：${row.storeCode} ${row.storeName}`;
  drawer.taskId = row.taskId;
  drawer.visible = true;
};
const onLoaded = (d: ReviewDetailData) => {
  drawer.title = `${d.task.ckReadOnly ? '查看' : '审核'}：${d.task.storeCode} ${d.task.storeName}（${d.task.currentStepName}）`;
};
const closeDetail = () => {
  drawer.visible = false;
  drawer.taskId = '';
};
const onDone = () => {
  closeDetail();
  getList();
};

const showReturns = () => {
  if (canViewReturns.value) resetQuery(true);
};
let mountedOnce = false;
onMounted(() => {
  if (defaultTenant.value) return;
  window.addEventListener('gs:show-review-returns', showReturns);
  if (canViewReturns.value && route.query.pendingReturn === '1') queryParams.value.status = 'pendingReturn';
  getList();
  loadRounds();
});
onActivated(() => {
  if (mountedOnce && route.query.pendingReturn === '1') showReturns();
  mountedOnce = true;
});
onBeforeUnmount(() => window.removeEventListener('gs:show-review-returns', showReturns));
</script>

<style scoped>
.filter-card { margin-bottom: var(--space-4, 16px); }
.return-meta { color: var(--el-color-danger); font-size: 12px; }
.return-reason { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-pagination { padding: 0 16px 16px; display: flex; justify-content: flex-end; }
</style>
