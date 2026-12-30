<template>
  <div class="list-page">
    <PageHeader v-if="defaultTenant" title="工资表批次" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_SETTLEMENT" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard v-show="showSearch" class="filter-card batch-filters">
        <el-form :model="queryParams" inline>
          <el-form-item label="批次号">
            <el-input v-model="queryParams.batchNo" clearable placeholder="请输入批次号" @keyup.enter="handleQuery" />
          </el-form-item>
          <el-form-item label="轮次">
            <el-select v-model="queryParams.roundId" clearable filterable remote placeholder="全部轮次" :remote-method="rounds.search" :loading="rounds.state.loading">
              <el-option v-for="r in rounds.state.rows" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
              <template v-if="rounds.state.hasMore" #footer>
                <el-button link type="primary" @click="rounds.more">加载更多轮次</el-button>
              </template>
            </el-select>
          </el-form-item>
          <el-form-item label="生成时间">
            <el-date-picker v-model="dateRange" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" range-separator="至"
              start-placeholder="开始时间" end-placeholder="结束时间" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
            <el-button @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
      </SurfaceCard>
      <SurfaceCard class="table-card">
      <PageHeader title="工资表批次" :total="total" subtitle="每次生成工资表形成一个批次，可重复下载，内容不变">
        <template #actions>
          <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
        </template>
      </PageHeader>
      <el-table v-loading="loading" border :data="batchList">
        <el-table-column label="批次号" align="center" prop="batchNo" width="140" />
        <el-table-column label="轮次" align="center" show-overflow-tooltip>
          <template #default="scope">{{ scope.row.roundName || '全部轮次' }}</template>
        </el-table-column>
        <el-table-column label="条目数" align="right" prop="itemCount" width="90" />
        <el-table-column label="访问员数" align="right" prop="visitorCount" width="90" />
        <el-table-column label="合计（元）" align="right" width="120">
          <template #default="scope">{{ formatAmount(scope.row.totalAmount) }}</template>
        </el-table-column>
        <el-table-column label="生成人" align="center" width="110">
          <template #default="scope">{{ scope.row.createByName || scope.row.createBy || '—' }}</template>
        </el-table-column>
        <el-table-column label="生成时间" align="center" width="170">
          <template #default="scope">{{ proxy?.parseTime(scope.row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="备注" align="center" prop="remark" show-overflow-tooltip />
        <el-table-column label="操作" width="160" align="center" fixed="right">
          <template #default="scope">
            <el-button v-hasPermi="['gs:settlement:list']" link type="primary" @click="openDetail(scope.row.batchId)">详情</el-button>
            <el-button v-hasPermi="['gs:settlement:export']" link type="primary" icon="Download" @click="handleExport(scope.row)">下载</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-pagination">
        <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
      </div>
      </SurfaceCard>
    </template>

    <el-drawer v-model="drawer.visible" :title="'批次 ' + (drawer.batch?.batchNo ?? '')" size="min(880px, 100vw)" append-to-body>
      <template #header="{ titleId, titleClass }">
        <h2 :id="titleId" :class="titleClass">批次 {{ drawer.batch?.batchNo ?? '' }}</h2>
        <el-button v-if="drawer.batch" v-hasPermi="['gs:settlement:export']" type="primary" icon="Download" @click="handleExport(drawer.batch)">下载 Excel</el-button>
      </template>
      <div v-loading="drawer.loading">
        <template v-if="drawer.batch">
          <div class="batch-metrics">
            <div><span>总金额（元）</span><strong>{{ formatAmount(drawer.batch.totalAmount) }}</strong></div>
            <div><span>访问员人数</span><strong>{{ drawer.batch.visitorCount }}</strong></div>
            <div><span>条目数</span><strong>{{ drawer.batch.itemCount }}</strong></div>
          </div>
          <el-descriptions :column="2" border class="mb-2">
            <el-descriptions-item label="批次号">{{ drawer.batch.batchNo }}</el-descriptions-item>
            <el-descriptions-item label="轮次">{{ drawer.batch.roundName || '全部轮次' }}</el-descriptions-item>
            <el-descriptions-item label="生成人">{{ drawer.batch.createByName || drawer.batch.createBy || '—' }}</el-descriptions-item>
            <el-descriptions-item label="生成时间">{{ proxy?.parseTime(drawer.batch.createTime) }}</el-descriptions-item>
            <el-descriptions-item label="备注" :span="2">{{ drawer.batch.remark || '—' }}</el-descriptions-item>
          </el-descriptions>
          <el-table border :data="drawer.batch.visitors ?? []" show-summary :summary-method="summaryMethod">
            <el-table-column label="访问员" prop="visitorName" min-width="100" show-overflow-tooltip />
            <el-table-column label="手机号" prop="mobile" width="130" />
            <el-table-column label="条目数" prop="itemCount" width="80" align="right" />
            <el-table-column label="任务结算" width="110" align="right">
              <template #default="scope">{{ formatAmount(scope.row.taskAmount) }}</template>
            </el-table-column>
            <el-table-column label="补偿" width="100" align="right">
              <template #default="scope">{{ formatAmount(scope.row.compensationAmount) }}</template>
            </el-table-column>
            <el-table-column label="合计" width="110" align="right">
              <template #default="scope">{{ formatAmount(scope.row.total) }}</template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup name="GsSettlementBatch" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { getBatch, listBatches, listSettlementRoundOptions, settlementBatchExportUrl } from '@/api/gs/settlement';
import { BatchQuery, BatchVO, BatchVisitorRow, SettlementRoundOption } from '@/api/gs/settlement/types';
import { useDynamicTenantStore } from '@/store/modules/dynamicTenant';
import { useOptionSearch } from './optionSearch';
import { isDefaultTenant } from '../common/tenant';
import { BRAND_TENANT_TIP_SETTLEMENT, batchTotals, formatAmount } from './settlement';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const route = useRoute();
const tenant = useDynamicTenantStore();

const defaultTenant = computed(() => isDefaultTenant());
const batchList = ref<BatchVO[]>([]);
const loading = ref(false);
const total = ref(0);
const initialQuery = (): BatchQuery => ({ pageNum: 1, pageSize: 10, batchNo: '', roundId: undefined });
const queryParams = ref<BatchQuery>(initialQuery());
const dateRange = ref<[string, string] | null>(null);
const showSearch = ref(true);
const rounds = useOptionSearch<SettlementRoundOption>(listSettlementRoundOptions, (row) => row.roundId,
  () => [queryParams.value.roundId]);
let listRequest = 0;

const getList = async () => {
  const requestId = ++listRequest;
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listBatches({ ...queryParams.value, beginTime: dateRange.value?.[0], endTime: dateRange.value?.[1] });
    if (requestId !== listRequest) return;
    batchList.value = res.rows;
    total.value = res.total;
  } finally {
    if (requestId === listRequest) loading.value = false;
  }
};

const handleQuery = () => {
  queryParams.value.pageNum = 1;
  getList();
};
const resetQuery = () => {
  queryParams.value = { ...initialQuery(), pageSize: queryParams.value.pageSize };
  dateRange.value = null;
  rounds.search();
  handleQuery();
};

const drawer = reactive({ visible: false, loading: false, batch: undefined as BatchVO | undefined });

let detailRequest = 0;
const openDetail = async (batchId: number | string) => {
  if (defaultTenant.value) return;
  const requestId = ++detailRequest;
  drawer.visible = true;
  drawer.loading = true;
  drawer.batch = undefined;
  try {
    const res = await getBatch(batchId);
    if (requestId === detailRequest) drawer.batch = res.data;
  } catch {
    if (requestId === detailRequest) drawer.visible = false;
  } finally {
    if (requestId === detailRequest) drawer.loading = false;
  }
};

const summaryMethod = ({ columns }: { columns: any[] }) => {
  const t = batchTotals((drawer.batch?.visitors ?? []) as BatchVisitorRow[]);
  const cells: Record<number, string> = {
    0: '合计',
    2: String(t.itemCount),
    3: formatAmount(t.taskAmount),
    4: formatAmount(t.compensationAmount),
    5: formatAmount(t.total)
  };
  return columns.map((_c, i) => cells[i] ?? '');
};

const handleExport = (row: BatchVO) => {
  proxy?.download(settlementBatchExportUrl(row.batchId), {}, `salary_${row.batchNo}.xlsx`);
};

watch(() => tenant.tenantId, () => {
  queryParams.value = initialQuery();
  dateRange.value = null;
  batchList.value = [];
  total.value = 0;
  loading.value = false;
  detailRequest++;
  drawer.visible = false;
  drawer.batch = undefined;
  rounds.reset();
  getList();
  if (!defaultTenant.value) rounds.search();
}, { immediate: true });

watch(() => route.query.batchId, (id) => {
  if (!defaultTenant.value && typeof id === 'string' && id) openDetail(id);
}, { immediate: true });
</script>

<style scoped>
/* 短批次号无需占满标准输入宽度，为起止时间和搜索按钮保留同一行。 */
@media (min-width: 1200px) {
  .batch-filters :deep(.el-form-item:first-child .el-input) { width: 9rem; }
  .batch-filters :deep(.el-form-item .el-select) { width: 10rem; }
}
.batch-metrics { display: flex; flex-wrap: wrap; gap: var(--space-3); margin-bottom: var(--space-3); }
.batch-metrics > div { display: flex; flex-direction: column; flex: 1 1 max-content; gap: var(--space-1); padding: var(--space-4); border-radius: var(--radius-sm); background: var(--surface-container-low); }
.batch-metrics span { color: var(--text-secondary); font-size: var(--fs-meta); }
.batch-metrics strong { color: var(--text-primary); font-size: var(--fs-page-title); font-variant-numeric: tabular-nums; }
</style>
