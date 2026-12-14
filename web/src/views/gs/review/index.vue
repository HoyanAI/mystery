<template>
  <div class="app-container p-2">
    <PageHeader title="审核工作台" subtitle="逐店查看访问员、AI 与 CK 判定，完成评分、通过或退回" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_ROUND" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard tier="lowest" class="filter-card">
        <el-form ref="queryFormRef" :model="queryParams" :inline="true">
          <el-form-item label="轮次" prop="roundId">
            <el-select v-model="queryParams.roundId" placeholder="全部轮次" clearable filterable style="width: 240px">
              <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态" prop="status">
            <el-select v-model="queryParams.status" placeholder="状态" clearable style="width: 120px">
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
            <el-button icon="Refresh" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
      </SurfaceCard>

      <SurfaceCard tier="lowest" no-pad class="table-card">
        <el-table v-loading="loading" border :data="list" @row-click="openDetail">
          <el-table-column label="轮次" prop="roundName" show-overflow-tooltip />
          <el-table-column label="门店编码" align="center" prop="storeCode" width="130" />
          <el-table-column label="门店名称" prop="storeName" show-overflow-tooltip />
          <el-table-column label="城市" align="center" prop="city" width="90" />
          <el-table-column label="承接人" align="center" prop="visitorName" width="100" />
          <el-table-column label="状态" align="center" width="90">
            <template #default="scope">
              <el-tag :type="statusMeta(TASK_STATUS, scope.row.status).type">{{ statusMeta(TASK_STATUS, scope.row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="当前步骤" align="center" prop="currentStepName" width="110" />
          <el-table-column label="提交次数" align="center" prop="submitCount" width="80" />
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
          <el-table-column label="最近提交" align="center" width="170">
            <template #default="scope">{{ proxy?.parseTime(scope.row.lastSubmitTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90" align="center" fixed="right">
            <template #default="scope">
              <el-button v-hasPermi="['gs:review:query']" link type="primary" @click.stop="openDetail(scope.row)">审核</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-pagination">
          <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
        </div>
      </SurfaceCard>
    </template>

    <el-drawer v-model="drawer.visible" :title="drawerTitle" size="100%" append-to-body destroy-on-close>
      <ReviewDetail v-if="drawer.taskId" :task-id="drawer.taskId" @loaded="onLoaded" @done="onDone" />
    </el-drawer>
  </div>
</template>

<script setup name="GsReview" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import ReviewDetail from './components/ReviewDetail.vue';
import { listReviewTasks } from '@/api/gs/review';
import type { ReviewDetail as ReviewDetailData, ReviewQuery, ReviewTaskVO } from '@/api/gs/review/types';
import { listRound } from '@/api/gs/round';
import type { RoundVO } from '@/api/gs/round/types';
import { BRAND_TENANT_TIP_ROUND, isDefaultTenant } from '../common/tenant';
import { TASK_STATUS, statusMeta } from '../task/status';
import { scoreText } from './review';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const defaultTenant = computed(() => isDefaultTenant());

const list = ref<ReviewTaskVO[]>([]);
const loading = ref(false);
const total = ref(0);
const queryFormRef = ref<ElFormInstance>();
const queryParams = ref<ReviewQuery>({ pageNum: 1, pageSize: 10, roundId: undefined, status: '', step: '', aiFailed: undefined, storeCode: '' });

const rounds = ref<RoundVO[]>([]);
const loadRounds = async () => {
  const all: RoundVO[] = [];
  for (const status of ['running', 'closing']) {
    const res = await listRound({ pageNum: 1, pageSize: 100, status });
    all.push(...res.rows);
  }
  rounds.value = all;
};

const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listReviewTasks(queryParams.value);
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
const resetQuery = () => {
  queryFormRef.value?.resetFields();
  queryParams.value.roundId = undefined;
  queryParams.value.aiFailed = undefined;
  handleQuery();
};

const drawer = reactive({ visible: false, taskId: '' as number | string, title: '' });
const drawerTitle = computed(() => (drawer.title ? `审核：${drawer.title}` : '审核'));
const openDetail = (row: ReviewTaskVO) => {
  drawer.title = `${row.storeCode} ${row.storeName}`;
  drawer.taskId = row.taskId;
  drawer.visible = true;
};
const onLoaded = (d: ReviewDetailData) => {
  drawer.title = `${d.task.storeCode} ${d.task.storeName}（${d.task.currentStepName}）`;
};
const onDone = () => {
  drawer.visible = false;
  getList();
};

onMounted(() => {
  if (defaultTenant.value) return;
  getList();
  loadRounds();
});
</script>

<style scoped>
.filter-card { margin-bottom: var(--space-4, 16px); }
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-pagination { padding: 0 16px 16px; display: flex; justify-content: flex-end; }
</style>
