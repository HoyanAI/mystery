<template>
  <div class="list-page">
    <PageHeader v-if="defaultTenant" title="审核工作台" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_ROUND" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard class="filter-card">
        <el-form ref="queryFormRef" :model="queryParams" :inline="true">
          <el-form-item label="轮次" prop="roundId">
            <el-select
              v-model="queryParams.roundId"
              placeholder="全部轮次"
              clearable
              filterable
              remote
              :remote-method="loadRounds"
              :loading="roundLoading"
              @change="closeDetail"
            >
              <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
            </el-select>
          </el-form-item>
          <el-form-item label="门店编码" prop="storeCode">
            <el-input v-model="queryParams.storeCode" placeholder="请输入门店编码" clearable @keyup.enter="handleQuery" />
          </el-form-item>
          <ListFilterActions :values="[queryParams.step, queryParams.aiFailed]" :loading="loading">
            <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
            <el-button @click="resetQuery()">重置</el-button>
            <template #more>
              <el-form-item label="步骤" prop="step">
                <el-input v-model="queryParams.step" placeholder="步骤编码" clearable @keyup.enter="handleQuery" />
              </el-form-item>
              <el-form-item label="AI 失败" prop="aiFailed">
                <el-select v-model="queryParams.aiFailed" placeholder="全部" clearable>
                  <el-option label="有" :value="true" />
                  <el-option label="无" :value="false" />
                </el-select>
              </el-form-item>
            </template>
          </ListFilterActions>
        </el-form>
      </SurfaceCard>

      <SurfaceCard class="table-card">
        <PageHeader title="审核工作台" :total="total" />
        <el-radio-group v-model="queryParams.status" class="status-filter" @change="handleQuery">
          <el-radio-button v-for="option in statusOptions" :key="option.value" :value="option.value">{{ option.label }}</el-radio-button>
        </el-radio-group>
        <el-table v-loading="loading" border :data="list" :row-class-name="rowClassName" @row-click="openDetail">
          <el-table-column label="门店" min-width="158">
            <template #default="{ row }">
              <div class="store-name">{{ row.storeName }}</div>
              <div class="subtext">{{ row.storeCode }} · {{ row.city || '—' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="轮次" prop="roundName" min-width="120" show-overflow-tooltip />
          <el-table-column label="承接人" align="center" prop="visitorName" width="100" />
          <el-table-column label="状态" align="center" width="110">
            <template #default="scope">
              <el-tag
                v-if="scope.row.status === 'scoring' && hasPendingReturn(scope.row) && !scope.row.pendingReturn.visitorCorrection"
                type="warning"
                >退回待处理</el-tag
              >
              <el-tag v-else :type="statusMeta(TASK_STATUS, scope.row.status).type">{{ statusMeta(TASK_STATUS, scope.row.status).label }}</el-tag>
              <div class="subtext">{{ scope.row.currentStepName }}</div>
              <el-tag v-if="scope.row.status === 'qc'" size="small" :type="scope.row.qcSampled ? 'warning' : 'info'">{{
                scope.row.qcSampled ? '抽中' : '未抽中'
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="list.some(hasPendingReturn)" label="退回步骤与原因" min-width="140">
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
          <el-table-column label="待判定" align="center" prop="pendingCount" width="72" />
          <el-table-column label="AI 失败" align="center" width="72">
            <template #default="scope">
              <el-tag v-if="scope.row.aiFailedCount > 0" type="danger">{{ scope.row.aiFailedCount }}</el-tag>
              <span v-else>0</span>
            </template>
          </el-table-column>
          <el-table-column label="总分" align="right" width="70">
            <template #default="scope">{{ scoreText(scope.row.total) }}</template>
          </el-table-column>
          <el-table-column label="访问员最近提交" align="center" width="170">
            <template #default="scope">
              <div>{{ proxy?.parseTime(scope.row.lastSubmitTime) }}</div>
              <div class="subtext">第 {{ scope.row.submitCount }} 次提交</div>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="72" align="center" fixed="right">
            <template #default="scope">
              <el-button v-if="canViewDetail" link type="primary" @click.stop="openDetail(scope.row)">{{
                scope.row.ckReadOnly ? '查看' : '审核'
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

    <el-drawer v-model="drawer.visible" class="review-drawer" :title="drawerTitle" size="100%" append-to-body destroy-on-close>
      <ReviewDetail
        v-if="drawer.visible && canViewDetail && drawer.taskId"
        :task-id="drawer.taskId"
        source="审核工作台"
        @close="closeDetail"
        @loaded="onLoaded"
        @done="onDone"
      />
    </el-drawer>
  </div>
</template>

<script setup name="GsReview" lang="ts">
import { onActivated } from 'vue';
import ListFilterActions from '@/components/common/ListFilterActions.vue';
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
const statusOptions = computed(() => [
  { label: '全部', value: '' },
  { label: TASK_STATUS.scoring.label, value: 'scoring' },
  { label: TASK_STATUS.rescoring.label, value: 'rescoring' },
  ...(canViewReturns.value ? [{ label: '退回待处理', value: 'pendingReturn' }] : []),
  { label: '待 QC', value: 'qc' }
]);
const rowClassName = ({ row }: { row: ReviewTaskVO }) => (row.status === 'rescoring' || hasPendingReturn(row) ? 'attention-row' : '');

const list = ref<ReviewTaskVO[]>([]);
const loading = ref(false);
const total = ref(0);
const queryFormRef = ref<ElFormInstance>();
const queryParams = ref<ReviewQuery>({ pageNum: 1, pageSize: 10, roundId: undefined, status: '', step: '', aiFailed: undefined, storeCode: '' });

const {
  options: rounds,
  loading: roundLoading,
  search: loadRounds
} = useRemoteOptions(
  listReviewRoundOptions,
  (r) => r.roundId,
  computed(() => queryParams.value.roundId)
);

let listSeq = 0;
const getList = async () => {
  const seq = ++listSeq;
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const params = { ...queryParams.value };
    if (params.status === 'pendingReturn') {
      delete params.status;
      if (canViewReturns.value) params.pendingReturn = true;
    }
    const res = await listReviewTasks(params);
    if (seq !== listSeq) return;
    const lastPage = Math.max(1, Math.ceil(res.total / queryParams.value.pageSize));
    if (!res.rows.length && queryParams.value.pageNum > lastPage) {
      queryParams.value.pageNum = lastPage;
      await getList();
      return;
    }
    list.value = res.rows;
    total.value = res.total;
  } finally {
    if (seq === listSeq) loading.value = false;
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
  if (canViewReturns.value && route.query.pendingReturn === '1') queryParams.value.status = 'pendingReturn';
  getList();
  loadRounds();
});
onActivated(() => {
  if (mountedOnce && route.query.pendingReturn === '1') showReturns();
  mountedOnce = true;
});
</script>

<style scoped>
.return-meta {
  color: var(--el-color-warning);
  font-size: var(--el-font-size-extra-small);
}
.return-reason {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.status-filter {
  margin-bottom: var(--space-3);
}
.store-name {
  font-weight: 600;
}
.subtext {
  color: var(--el-text-color-secondary);
  font-size: var(--el-font-size-extra-small);
}
:deep(.attention-row) {
  --el-table-tr-bg-color: var(--el-color-warning-light-9);
}
</style>
