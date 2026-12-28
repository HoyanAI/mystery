<template>
  <div class="app-container p-2">
    <PageHeader title="全国汇总" subtitle="按全国、大区、小区、门店维度查看完成率、得分与通过率" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_REPORT" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard tier="lowest" class="filter-card">
        <el-form :inline="true">
          <el-form-item label="轮次">
            <el-select v-model="roundId" placeholder="请选择轮次" filterable style="width: 260px" @change="load">
              <el-option v-for="r in rounds" :key="r.roundId" :label="roundLabel(r)" :value="r.roundId" />
            </el-select>
          </el-form-item>
          <el-form-item label="维度">
            <el-radio-group v-model="dimension" @change="load">
              <el-radio-button v-for="d in DIMENSIONS" :key="d.value" :value="d.value">{{ d.label }}</el-radio-button>
            </el-radio-group>
          </el-form-item>
        </el-form>
        <div v-if="summary" class="muted">合格线：{{ scoreText(summary.passLine) }} 分</div>
      </SurfaceCard>

      <SurfaceCard tier="lowest" no-pad class="table-card">
        <div v-hasPermi="['gs:report:export']" class="table-actions">
          <div class="list-toolbar mb8">
            <el-button v-hasPermi="['gs:report:export']" plain icon="Download" :disabled="!roundId" @click="exportSummary">导出汇总</el-button>
            <el-button v-hasPermi="['gs:report:export']" plain icon="Download" :disabled="!roundId" @click="exportTasks">导出明细</el-button>
          </div>
        </div>
        <el-table v-loading="loading" border :data="summary?.rows ?? []" empty-text="暂无数据">
          <el-table-column :label="dimLabel" prop="label" min-width="160" show-overflow-tooltip />
          <el-table-column label="任务数" prop="taskCount" align="right" width="90" />
          <el-table-column label="已放行" prop="releasedCount" align="right" width="90" />
          <el-table-column label="完成率" width="200">
            <template #default="scope">
              <el-progress :percentage="ratePercent(scope.row.completionRate)" :stroke-width="12" :format="() => rateText(scope.row.completionRate)" />
            </template>
          </el-table-column>
          <el-table-column label="平均分" align="right" width="100">
            <template #default="scope">{{ scoreText(scope.row.avgTotal) }}</template>
          </el-table-column>
          <el-table-column label="合格数" prop="passCount" align="right" width="90" />
          <el-table-column label="通过率" width="200">
            <template #default="scope">
              <el-progress :percentage="ratePercent(scope.row.passRate)" :stroke-width="12" :format="() => rateText(scope.row.passRate)" status="success" />
            </template>
          </el-table-column>
        </el-table>
      </SurfaceCard>

      <SurfaceCard v-if="summary?.moduleAverages?.length" tier="lowest" class="mt-2">
        <div class="section-title">各模块平均分</div>
        <div class="modules">
          <div v-for="m in summary.moduleAverages" :key="m.moduleKey" class="module-bar">
            <span class="name">{{ m.title }}</span>
            <el-progress :percentage="moduleBarPercent(m.avg)" :show-text="false" :stroke-width="10" class="bar" />
            <span class="val">{{ scoreText(m.avg) }}</span>
          </div>
        </div>
      </SurfaceCard>
    </template>
  </div>
</template>

<script setup name="GsReportSummary" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { REPORT_EXPORT, REPORT_EXPORT_TASKS, getReportSummary, listReportRounds } from '@/api/gs/report';
import type { ReportRound, ReportSummary, SummaryDimension } from '@/api/gs/report/types';
import { BRAND_TENANT_TIP_REPORT, isDefaultTenant } from '../common/tenant';
import { DIMENSIONS, moduleBarPercent, ratePercent, roundLabel, rateText, scoreText } from './report';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const defaultTenant = computed(() => isDefaultTenant());

const rounds = ref<ReportRound[]>([]);
const roundId = ref<number | string>();
const dimension = ref<SummaryDimension>('national');
const loading = ref(false);
const summary = ref<ReportSummary>();
let seq = 0;

const dimLabel = computed(() => DIMENSIONS.find((d) => d.value === dimension.value)?.label ?? '');

const load = async () => {
  if (defaultTenant.value || !roundId.value) return;
  const my = ++seq;
  loading.value = true;
  try {
    const res = await getReportSummary(roundId.value, dimension.value);
    if (my === seq) summary.value = res.data;
  } finally {
    if (my === seq) loading.value = false;
  }
};

const exportSummary = () => {
  proxy?.download(REPORT_EXPORT, { roundId: roundId.value, dimension: dimension.value }, `report_summary_${new Date().getTime()}.xlsx`);
};
const exportTasks = () => {
  proxy?.download(REPORT_EXPORT_TASKS, { roundId: roundId.value }, `report_tasks_${new Date().getTime()}.xlsx`);
};

onMounted(async () => {
  if (defaultTenant.value) return;
  const res = await listReportRounds();
  rounds.value = res.data ?? [];
  if (rounds.value.length) {
    roundId.value = rounds.value[0].roundId;
    load();
  }
});
</script>

<style scoped>
.muted { color: var(--el-text-color-secondary); font-size: 12px; }
.section-title { margin-bottom: 10px; font-weight: 600; }
.modules { display: grid; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); gap: 6px 24px; }
.module-bar { display: flex; align-items: center; gap: 8px; }
.module-bar .name { width: 120px; flex: none; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.module-bar .bar { flex: 1; }
.module-bar .val { width: 56px; text-align: right; flex: none; }
</style>
