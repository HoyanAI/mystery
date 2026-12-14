<template>
  <div class="app-container p-2">
    <PageHeader title="工资表批次" subtitle="每次生成工资表形成一个批次，可重复下载，内容不变" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_SETTLEMENT" type="warning" show-icon :closable="false" class="mb-2" />
    <SurfaceCard v-else tier="lowest" no-pad class="table-card">
      <div class="table-actions">
        <el-row :gutter="10" class="mb8">
          <right-toolbar :search="false" @query-table="getList"></right-toolbar>
        </el-row>
      </div>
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
            <el-button v-hasPermi="['gs:settlement:export']" link type="success" icon="Download" @click="handleExport(scope.row)">下载</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-pagination">
        <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
      </div>
    </SurfaceCard>

    <el-drawer v-model="drawer.visible" :title="'批次 ' + (drawer.batch?.batchNo ?? '')" size="760px" append-to-body>
      <div v-loading="drawer.loading">
        <template v-if="drawer.batch">
          <el-descriptions :column="2" border class="mb-2">
            <el-descriptions-item label="批次号">{{ drawer.batch.batchNo }}</el-descriptions-item>
            <el-descriptions-item label="轮次">{{ drawer.batch.roundName || '全部轮次' }}</el-descriptions-item>
            <el-descriptions-item label="生成人">{{ drawer.batch.createByName || drawer.batch.createBy || '—' }}</el-descriptions-item>
            <el-descriptions-item label="生成时间">{{ proxy?.parseTime(drawer.batch.createTime) }}</el-descriptions-item>
            <el-descriptions-item label="条目数">{{ drawer.batch.itemCount }}</el-descriptions-item>
            <el-descriptions-item label="合计（元）">{{ formatAmount(drawer.batch.totalAmount) }}</el-descriptions-item>
            <el-descriptions-item label="备注" :span="2">{{ drawer.batch.remark || '—' }}</el-descriptions-item>
          </el-descriptions>
          <el-button v-hasPermi="['gs:settlement:export']" type="success" plain icon="Download" class="mb-2" @click="handleExport(drawer.batch)">下载 Excel</el-button>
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
import { getBatch, listBatches, settlementBatchExportUrl } from '@/api/gs/settlement';
import { BatchQuery, BatchVO, BatchVisitorRow } from '@/api/gs/settlement/types';
import { isDefaultTenant } from '../common/tenant';
import { BRAND_TENANT_TIP_SETTLEMENT, batchTotals, formatAmount } from './settlement';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const route = useRoute();

const defaultTenant = computed(() => isDefaultTenant());
const batchList = ref<BatchVO[]>([]);
const loading = ref(false);
const total = ref(0);
const queryParams = ref<BatchQuery>({ pageNum: 1, pageSize: 10 });

const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listBatches(queryParams.value);
    batchList.value = res.rows;
    total.value = res.total;
  } finally {
    loading.value = false;
  }
};

const drawer = reactive({ visible: false, loading: false, batch: undefined as BatchVO | undefined });

const openDetail = async (batchId: number | string) => {
  drawer.visible = true;
  drawer.loading = true;
  drawer.batch = undefined;
  try {
    const res = await getBatch(batchId);
    drawer.batch = res.data;
  } catch {
    drawer.visible = false;
  } finally {
    drawer.loading = false;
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

onMounted(() => {
  getList();
  const id = route.query.batchId;
  if (!defaultTenant.value && typeof id === 'string' && id) openDetail(id);
});
</script>

<style scoped>
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-actions { padding: 16px 16px 0; }
.table-pagination { padding: 0 16px 16px; display: flex; justify-content: flex-end; }
</style>
