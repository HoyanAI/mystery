<template>
  <div class="list-page">
    <PageHeader v-if="defaultTenant" title="全国汇总" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_REPORT" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard class="filter-card">
        <el-form :inline="true">
          <el-form-item label="轮次">
            <el-select v-model="roundId" placeholder="请选择轮次" filterable class="round-select" @change="load">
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

      <SurfaceCard class="table-card">
        <PageHeader title="全国汇总">
          <template #actions>
            <span v-hasPermi="['gs:report:export']" class="muted">明细覆盖本轮授权范围</span>
            <el-button v-hasPermi="['gs:report:export']" plain icon="Download" :disabled="!roundId" @click="exportSummary">导出汇总</el-button>
            <el-button v-hasPermi="['gs:report:export']" plain icon="Download" :disabled="!roundId" @click="exportTasks">导出明细</el-button>
          </template>
        </PageHeader>
        <el-table v-loading="loading" stripe :data="summary?.rows ?? []" empty-text="暂无数据">
          <el-table-column :label="dimLabel" prop="label" min-width="160" show-overflow-tooltip />
          <el-table-column label="任务数" prop="taskCount" align="right" width="90" />
          <el-table-column label="已放行" prop="releasedCount" align="right" width="90" />
          <el-table-column label="完成率" min-width="180">
            <template #default="scope">
              <el-progress :percentage="ratePercent(scope.row.completionRate)" :format="() => rateText(scope.row.completionRate)" />
            </template>
          </el-table-column>
          <el-table-column label="平均分" align="right" width="100">
            <template #default="scope"><strong class="average-score">{{ scoreText(scope.row.avgTotal) }}</strong></template>
          </el-table-column>
          <el-table-column label="合格数" prop="passCount" align="right" width="90" />
          <el-table-column label="通过率" min-width="180">
            <template #default="scope">
              <el-progress :percentage="ratePercent(scope.row.passRate)" :format="() => rateText(scope.row.passRate)" color="var(--el-color-success)" />
            </template>
          </el-table-column>
        </el-table>
      </SurfaceCard>

      <SurfaceCard v-if="summary?.moduleAverages?.length" tier="lowest" class="mt-2">
        <h2 class="section-title">各模块平均分</h2>
        <div class="modules">
          <div v-for="m in summary.moduleAverages" :key="m.moduleKey" class="module-bar">
            <span class="name">{{ m.title }}</span>
            <el-progress :percentage="moduleBarPercent(m.avg)" :show-text="false" class="bar" />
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
.muted { color: var(--text-secondary); font-size: var(--fs-meta); }
.round-select { min-width: min(260px, 100%); }
.average-score { font-size: var(--fs-section); color: var(--color-primary); }
.section-title { margin: 0 0 var(--space-3); font-size: var(--fs-section); line-height: var(--lh-section); font-weight: 600; }
.modules { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 22rem), 1fr)); gap: var(--space-4) var(--space-5); }
.module-bar { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: center; gap: var(--space-1) var(--space-2); }
.module-bar .name { overflow-wrap: anywhere; }
.module-bar .bar { grid-row: 2; grid-column: 1 / -1; }
.module-bar .val { grid-row: 1; grid-column: 2; font-weight: 600; text-align: right; }
</style>
