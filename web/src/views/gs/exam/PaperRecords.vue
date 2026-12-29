<template>
  <div class="paper-records">
    <el-tabs v-model="tab">
      <el-tab-pane label="考试记录" name="attempts">
        <el-form :inline="true" :model="query" class="attempt-filters" @submit.prevent>
          <el-form-item label="访问员">
            <el-input v-model="query.keyword" placeholder="昵称、手机号或姓名" clearable style="width: 180px" @keyup.enter="handleQuery" />
          </el-form-item>
          <el-form-item label="是否通过">
            <el-select v-model="query.passed" placeholder="全部" clearable style="width: 120px">
              <el-option label="已通过" :value="true" />
              <el-option label="未通过" :value="false" />
            </el-select>
          </el-form-item>
          <el-form-item v-if="scope === 'project' && rounds.length" label="轮次">
            <el-select v-model="query.roundId" placeholder="全部轮次" clearable filterable style="width: 200px">
              <el-option v-for="r in rounds" :key="String(r.roundId)" :label="r.roundName" :value="r.roundId" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
            <el-button icon="Refresh" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <el-table v-loading="loading" border :data="attempts" empty-text="暂无考试记录">
          <el-table-column label="访问员" prop="visitorName" min-width="120" show-overflow-tooltip />
          <el-table-column v-if="scope === 'project'" label="轮次" prop="roundName" min-width="130" show-overflow-tooltip />
          <el-table-column label="版本" width="70" align="center"><template #default="{ row }">v{{ row.versionNo }}</template></el-table-column>
          <el-table-column label="第几次" prop="attemptNo" width="80" align="center" />
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.voided" type="info">已重置</el-tag>
              <el-tag v-else-if="row.status === 'doing'" type="primary">考试中</el-tag>
              <el-tag v-else-if="row.passed" type="success">已通过</el-tag>
              <el-tag v-else type="danger">未通过</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="得分" width="110" align="center">
            <template #default="{ row }">{{ row.status === 'submitted' ? row.score + ' / ' + row.totalScore : '-' }}</template>
          </el-table-column>
          <el-table-column label="开考时间" width="170" align="center"><template #default="{ row }">{{ parseTime(row.startTime) }}</template></el-table-column>
          <el-table-column label="交卷时间" width="170" align="center"><template #default="{ row }">{{ row.submitTime ? parseTime(row.submitTime) : '-' }}</template></el-table-column>
          <el-table-column v-if="canReset" label="操作" width="110" align="center" fixed="right">
            <template #default="{ row }">
              <el-button v-if="canResetAttempt(row)" link type="danger" @click="handleReset(row)">重置次数</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="pager">
          <pagination v-show="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize" :total="total" @pagination="getList" />
        </div>
      </el-tab-pane>

      <el-tab-pane label="错题统计" name="stats">
        <el-empty v-if="latestVersionNo <= 0" description="试卷还没有发布，暂无统计" :image-size="80" />
        <template v-else>
          <div class="stats-bar">
            <span>版本</span>
            <el-select v-model="statsVersion" style="width: 120px" @change="loadStats">
              <el-option v-for="v in versionNos" :key="v" :label="'v' + v" :value="v" />
            </el-select>
          </div>
          <div v-if="stats" v-loading="statsLoading" class="stats-tiles">
            <div class="tile"><span>参考人数</span><strong>{{ stats.visitorCount }}</strong></div>
            <div class="tile"><span>通过人数</span><strong>{{ stats.passedCount }}</strong></div>
            <div class="tile"><span>首考通过人数</span><strong>{{ stats.firstPassCount }}</strong></div>
            <div class="tile"><span>交卷次数</span><strong>{{ stats.submitCount }}</strong></div>
          </div>
          <el-table v-if="stats" border :data="wrongRows" empty-text="暂无题目" :default-sort="{ prop: 'no', order: 'ascending' }" @sort-change="onSort">
            <el-table-column label="题号" prop="no" width="80" align="center" sortable="custom" />
            <el-table-column label="题型" width="80" align="center"><template #default="{ row }">{{ KIND_LABEL[row.kind] ?? row.kind }}</template></el-table-column>
            <el-table-column label="题干" prop="title" min-width="260" show-overflow-tooltip />
            <el-table-column label="答错次数" prop="wrongCount" width="100" align="center" />
            <el-table-column label="答错率" prop="rate" width="110" align="center" sortable="custom">
              <template #default="{ row }">{{ formatRate(row.rate) }}</template>
            </el-table-column>
          </el-table>
          <p class="hint">答错率 = 答错次数 / 交卷次数，漏答也算答错。</p>
        </template>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import modal from '@/plugins/modal';
import { parseTime } from '@/utils/ruoyi';
import { checkPermi } from '@/utils/permission';
import { getExamStats, listExamAttempts, listExamVersions, resetExamAttempts } from '@/api/gs/exam';
import type { ExamAttemptQuery, ExamAttemptVO, ExamScope, ExamStatsVO } from '@/api/gs/exam/types';
import { listRound } from '@/api/gs/round';
import type { RoundVO } from '@/api/gs/round/types';
import { ask } from '../common/confirm';
import { examPerm } from './permissions';
import { KIND_LABEL, buildWrongRows, canResetAttempt, formatRate } from './questions';

const props = defineProps<{ scope: ExamScope; paperId: number | string; projectId?: number | string; latestVersionNo: number; readonly?: boolean }>();

const tab = ref('attempts');
const canReset = computed(() => !props.readonly && checkPermi([examPerm(props.scope, 'reset')]));

// ---- 记录
const loading = ref(false);
const attempts = ref<ExamAttemptVO[]>([]);
const total = ref(0);
const query = reactive<Partial<ExamAttemptQuery>>({ pageNum: 1, pageSize: 10, keyword: '', passed: undefined, roundId: undefined });
const rounds = ref<RoundVO[]>([]);

const getList = async () => {
  loading.value = true;
  try {
    const res = await listExamAttempts(props.scope, props.paperId, {
      ...query,
      keyword: query.keyword?.trim() || undefined
    });
    attempts.value = res.rows;
    total.value = res.total;
  } finally {
    loading.value = false;
  }
};
const handleQuery = () => {
  query.pageNum = 1;
  void getList();
};
const resetQuery = () => {
  Object.assign(query, { keyword: '', passed: undefined, roundId: undefined });
  handleQuery();
};

const handleReset = async (row: ExamAttemptVO) => {
  if (!(await ask(modal.confirm('确认重置“' + row.visitorName + '”的考试次数吗？重置后可以重新考试，已有记录会保留。')))) return;
  await resetExamAttempts(props.scope, props.paperId, {
    visitorId: row.visitorId,
    roundId: props.scope === 'project' ? row.roundId : undefined
  });
  modal.msgSuccess('已重置');
  await getList();
};

// 轮次下拉：没有轮次查看权限时不显示筛选
const loadRounds = async () => {
  if (props.scope !== 'project' || !props.projectId || !checkPermi(['gs:round:list'])) return;
  try {
    rounds.value = (await listRound({ projectId: props.projectId, pageNum: 1, pageSize: 100 } as any)).rows;
  } catch {
    rounds.value = [];
  }
};

// ---- 统计
const statsLoading = ref(false);
const stats = ref<ExamStatsVO>();
const statsVersion = ref<number>();
const versionNos = ref<number[]>([]);
const sort = ref<'asc' | 'desc' | null>(null);
const wrongRows = computed(() => (stats.value ? buildWrongRows(stats.value.questions, stats.value.submitCount, sort.value) : []));
const onSort = (e: { prop: string; order: string | null }) => {
  sort.value = e.prop === 'rate' && e.order ? (e.order === 'ascending' ? 'asc' : 'desc') : null;
};

const loadStats = async () => {
  if (props.latestVersionNo <= 0) return;
  statsLoading.value = true;
  try {
    stats.value = (await getExamStats(props.scope, props.paperId, statsVersion.value)).data;
  } finally {
    statsLoading.value = false;
  }
};
const loadVersions = async () => {
  if (props.latestVersionNo <= 0) return;
  versionNos.value = ((await listExamVersions(props.scope, props.paperId)).data ?? []).map((v) => v.versionNo).sort((a, b) => b - a);
  statsVersion.value = versionNos.value[0];
  await loadStats();
};

watch(() => props.latestVersionNo, () => void loadVersions());
onMounted(() => {
  void getList();
  void loadRounds();
  void loadVersions();
});
</script>

<style scoped>
.attempt-filters :deep(.el-form-item) { margin: 0 var(--space-4) var(--space-3) 0; }
.pager { display: flex; justify-content: flex-end; margin-top: 8px; }
.stats-bar { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; }
.stats-tiles { display: flex; gap: 12px; flex-wrap: wrap; margin-bottom: 12px; }
.tile { min-width: 130px; padding: 10px 16px; border-radius: 8px; background: var(--surface-container-low); display: flex; flex-direction: column; gap: 4px; }
.tile span { color: var(--text-muted); font-size: 12px; }
.tile strong { font-size: 20px; }
.hint { color: var(--text-muted); font-size: 12px; margin: 8px 0 0; }
</style>
