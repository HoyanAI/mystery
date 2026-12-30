<template>
  <div class="list-page">
    <PageHeader v-if="defaultTenant" title="门店报告" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_REPORT" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard class="filter-card">
        <el-form ref="queryFormRef" :model="queryParams" :inline="true">
          <el-form-item label="轮次" prop="roundId">
            <el-select v-model="queryParams.roundId" placeholder="请选择轮次" filterable @change="handleQuery">
              <el-option v-for="r in rounds" :key="r.roundId" :label="roundLabel(r)" :value="r.roundId" />
            </el-select>
          </el-form-item>
          <el-form-item label="城市" prop="city"><el-input v-model="queryParams.city" clearable @keyup.enter="handleQuery" /></el-form-item>
          <el-form-item label="门店编码" prop="storeCode"><el-input v-model="queryParams.storeCode" clearable @keyup.enter="handleQuery" /></el-form-item>
          <ListFilterActions :values="[queryParams.region, queryParams.subRegion]" :loading="loading">
            <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
            <el-button @click="resetQuery">重置</el-button>
            <template #more>
              <el-form-item label="大区" prop="region"><el-input v-model="queryParams.region" clearable @keyup.enter="handleQuery" /></el-form-item>
              <el-form-item label="小区" prop="subRegion"><el-input v-model="queryParams.subRegion" clearable @keyup.enter="handleQuery" /></el-form-item>
            </template>
          </ListFilterActions>
        </el-form>
      </SurfaceCard>

      <SurfaceCard class="table-card">
        <PageHeader title="门店报告" :total="total">
          <template #actions>
            <span v-hasPermi="['gs:report:export']" class="export-scope">导出本轮授权范围全部明细，地区及门店筛选仅用于列表查询</span>
            <el-button v-hasPermi="['gs:report:export']" plain icon="Download" :disabled="!queryParams.roundId" @click="handleExport">导出明细</el-button>
          </template>
        </PageHeader>
        <el-table v-loading="loading" border :data="list" @row-click="openDetail">
          <el-table-column label="门店" min-width="190">
            <template #default="{ row }">
              <div class="store-name">{{ row.storeName }}</div>
              <div class="secondary-text">{{ row.storeCode }}</div>
            </template>
          </el-table-column>
          <el-table-column label="区域" min-width="180">
            <template #default="{ row }">
              <div>{{ row.region || '—' }} / {{ row.subRegion || '—' }}</div>
              <div class="secondary-text">{{ row.city || '—' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="总分" align="right" width="90">
            <template #default="scope"><strong class="report-score">{{ scoreText(scope.row.total) }}</strong></template>
          </el-table-column>
          <el-table-column label="合格" align="center" width="90">
            <template #default="scope"><el-tag :type="passMeta(scope.row.passed).type">{{ passMeta(scope.row.passed).label }}</el-tag></template>
          </el-table-column>
          <el-table-column v-if="staff" label="上传报告" align="center" width="90">
            <template #default="scope">{{ scope.row.publishedFileCount ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="放行时间" align="center" width="170">
            <template #default="scope">{{ proxy?.parseTime(scope.row.releasedTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90" align="center" fixed="right">
            <template #default="scope">
              <el-button v-hasPermi="['gs:report:query']" link type="primary" @click.stop="openDetail(scope.row)">查看</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-pagination">
          <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
        </div>
      </SurfaceCard>
    </template>

    <el-drawer v-model="drawer.visible" title="门店报告" class="report-drawer" size="min(100%, max(90%, 760px))" append-to-body destroy-on-close>
      <ReportDetail v-if="drawer.taskId" :task-id="drawer.taskId" :staff="staff" @open-appeal="drawer.visible = false" />
    </el-drawer>
  </div>
</template>

<script setup name="GsReport" lang="ts">
import ListFilterActions from '@/components/common/ListFilterActions.vue';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import ReportDetail from './components/ReportDetail.vue';
import { REPORT_EXPORT_TASKS, listReportRounds, listReportTasks } from '@/api/gs/report';
import type { ReportRound, ReportTaskQuery, ReportTaskRow } from '@/api/gs/report/types';
import { useUserStore } from '@/store/modules/user';
import { BRAND_TENANT_TIP_REPORT, DEFAULT_TENANT_ID, isDefaultTenant } from '../common/tenant';
import { passMeta, roundLabel, scoreText } from './report';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const defaultTenant = computed(() => isDefaultTenant());
// 与后端 GsStoreScope 一致，按登录租户区分员工和客户，切换品牌不改变身份。
const staff = computed(() => useUserStore().tenantId === DEFAULT_TENANT_ID);

const list = ref<ReportTaskRow[]>([]);
const loading = ref(false);
const total = ref(0);
const rounds = ref<ReportRound[]>([]);
const queryFormRef = ref<ElFormInstance>();
const queryParams = ref<ReportTaskQuery>({ pageNum: 1, pageSize: 10, roundId: undefined, region: '', subRegion: '', city: '', storeCode: '' });
const drawer = reactive<{ visible: boolean; taskId?: number | string }>({ visible: false });

const getList = async () => {
  if (defaultTenant.value || !queryParams.value.roundId) {
    list.value = [];
    total.value = 0;
    return;
  }
  loading.value = true;
  try {
    const res = await listReportTasks(queryParams.value);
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
  const roundId = queryParams.value.roundId;
  queryFormRef.value?.resetFields();
  queryParams.value.roundId = roundId;
  handleQuery();
};

const handleExport = () => {
  proxy?.download(REPORT_EXPORT_TASKS, { roundId: queryParams.value.roundId }, `report_tasks_${new Date().getTime()}.xlsx`);
};

const openDetail = (row: ReportTaskRow) => {
  drawer.taskId = row.taskId;
  drawer.visible = true;
};

onMounted(async () => {
  if (defaultTenant.value) return;
  const res = await listReportRounds();
  rounds.value = res.data ?? [];
  if (rounds.value.length) {
    queryParams.value.roundId = rounds.value[0].roundId;
    getList();
  }
});
</script>

<style scoped>
:global(.report-drawer .el-drawer__header) {
  padding: var(--space-3) var(--space-4) 0;
  margin-bottom: 0;
}
:global(.report-drawer .el-drawer__body) { padding: 0 var(--space-4) var(--space-3); }
.store-name { font-weight: 600; overflow-wrap: anywhere; }
.secondary-text, .export-scope { color: var(--text-secondary); font-size: var(--fs-meta); overflow-wrap: anywhere; }
.report-score { color: var(--color-primary); font-size: var(--fs-section); }
.export-scope { max-width: 100%; }
</style>
