<template>
  <div class="project-workspace">
    <PageHeader class="project-header" :title="project?.projectName || '项目详情'" :subtitle="project?.status === '1' ? '已归档' : undefined">
      <template #actions>
        <div v-if="project" v-loading="loadingOverview" class="project-summary">
          <span>项目问卷 <strong>{{ canQuestionnaires && questionnairesLoaded ? questionnaires.length + ' 份' : '—' }}</strong></span>
          <span>审查轮次 <strong>{{ roundsLoaded ? rounds.length + ' 轮' : '—' }}</strong></span>
          <span>执行中轮次 <strong>{{ roundsLoaded ? runningCount + ' 轮' : '—' }}</strong></span>
          <div class="project-progress" aria-label="项目任务进度">
            <template v-if="projectTaskTotal">
              <span>已放行 {{ countStatus(projectCounts, 'released') }} / {{ projectTaskTotal }}</span>
              <el-progress :percentage="projectProgress" />
            </template>
            <span v-else>{{ !canTasks ? '无权查看任务' : projectCounts ? '暂无单店任务' : '—' }}</span>
          </div>
        </div>
        <div class="project-actions">
          <el-button icon="ArrowLeft" @click="$emit('back')">返回项目列表</el-button>
          <el-button v-if="project && canQuestionnaires" icon="Document" @click="setPanel('questionnaires')">管理问卷</el-button>
          <el-button v-if="project && canExams" icon="EditPen" @click="setPanel('exams')">管理考试</el-button>
          <el-button v-if="project && canCreateRound" type="primary" icon="Plus" @click="roundActions?.openCreate(expandedId || undefined)">创建审查轮次</el-button>
        </div>
      </template>
    </PageHeader>
    <el-skeleton v-if="loadingProject" animated :rows="4" />
    <el-empty v-else-if="!project" description="项目不存在或没有查看权限" />
    <template v-else>
      <el-alert v-if="overviewError" class="mb-2" type="warning" show-icon :closable="false" title="部分项目数据加载失败">
        <el-button link type="primary" @click="loadOverview">重新加载</el-button>
      </el-alert>
      <div class="project-panels">
        <SurfaceCard class="workspace-panel">
          <div class="panel-heading">
            <h2>项目问卷</h2>
            <el-button v-if="canRounds" link type="primary" @click="setPanel('rounds')">管理轮次</el-button>
          </div>
          <div class="panel-scroll" v-loading="loadingOverview">
            <el-empty
              v-if="!questionnaireGroups.length"
              :image-size="68"
              :description="questionnairesLoaded || roundsLoaded ? '暂无项目问卷' : '暂无可查看的问卷'"
            />
            <div v-for="group in questionnaireGroups" :key="group.id" class="questionnaire-item">
              <button type="button" class="questionnaire-node" :aria-expanded="expandedId === group.id" @click="toggleQuestionnaire(group.id)">
                <el-icon><Document /></el-icon>
                <span class="tree-label">{{ group.name }}</span>
                <span v-if="roundsLoaded" class="muted">{{ group.rounds.length }} 轮</span>
                <el-icon><ArrowDown v-if="expandedId === group.id" /><ArrowRight v-else /></el-icon>
              </button>
              <div v-if="expandedId === group.id" class="round-branch">
                <div v-if="!group.rounds.length" class="muted round-empty">{{ canRounds ? '暂无审查轮次' : '无权查看审查轮次' }}</div>
                <button
                  v-for="round in group.rounds"
                  :key="round.roundId"
                  type="button"
                  class="round-node"
                  :aria-pressed="selectedRound === round"
                  @click="chooseRound(round)"
                >
                  <span class="tree-label">{{ round.roundName }}</span>
                  <el-tag size="small" :type="statusMeta(ROUND_STATUS, round.status).type">{{ statusMeta(ROUND_STATUS, round.status).label }}</el-tag>
                </button>
              </div>
            </div>
          </div>
        </SurfaceCard>

        <SurfaceCard class="workspace-panel">
          <el-empty v-if="!selectedRound" class="detail-empty" :image-size="90" :description="emptyDetail" />
          <template v-else>
            <div class="panel-heading round-header">
              <div class="round-heading">
                <h2>{{ selectedRound.roundName }}</h2>
                <el-tag :type="statusMeta(ROUND_STATUS, selectedRound.status).type">{{ statusMeta(ROUND_STATUS, selectedRound.status).label }}</el-tag>
              </div>
              <div class="round-actions">
                <el-button v-if="canQueryRound" @click="roundActions?.openRoster(selectedRound)">名单</el-button>
                <el-button v-if="!isDraft && canTasks" @click="openRoundPanel('tasks')">调价</el-button>
                <el-button v-if="isRunning && canDispatch" type="primary" icon="Position" @click="openRoundPanel('dispatch')">派店</el-button>
              </div>
            </div>
            <div class="round-meta muted">
              <span>{{ selectedRound.questionnaireName || expandedGroup?.name }} · {{ selectedRound.versionNo ? 'v' + selectedRound.versionNo : '版本不可用' }} {{ selectedRound.versionName }}</span>
              <span>{{ selectedRound.startDate }} 至 {{ selectedRound.endDate }}</span>
              <span>{{ selectedRound.storeCount }} 家门店</span>
            </div>
            <h3 v-if="isDraft" class="store-heading">待测门店名单</h3>
            <div v-else-if="canTasks" class="task-filters" aria-label="本轮任务状态">
              <el-button
                v-for="group in taskGroups"
                :key="group.name"
                :type="taskFilter === group.name ? 'primary' : 'default'"
                :aria-pressed="taskFilter === group.name"
                plain
                @click="chooseTaskFilter(group.name)"
              >
                {{ group.label }} {{ roundCounts ? groupCount(roundCounts, group) : '—' }}
              </el-button>
              <el-button
                v-if="canApprovePrice"
                :type="pendingPriceOnly ? 'primary' : pendingPriceCount ? 'warning' : 'default'"
                :aria-pressed="pendingPriceOnly"
                plain
                @click="chooseTaskFilter('pendingPrice')"
              >待调价审批 {{ pendingPriceCount ?? '—' }}</el-button>
              <el-button v-if="isRunning && (canDispatch || canApprovePrice)" link type="primary" icon="Refresh" @click="refreshRound">刷新</el-button>
            </div>
            <el-alert v-if="roundError || taskError" type="warning" show-icon :closable="false" title="轮次明细加载失败">
              <el-button link type="primary" @click="refreshRound">重新加载</el-button>
            </el-alert>
            <div class="panel-scroll detail-scroll">
              <template v-if="isDraft">
                <el-table v-if="canQueryRound" v-loading="loadingRound" :data="stores" :empty-text="roundError ? '名单加载失败' : '尚未配置待测门店'" row-key="id">
                  <el-table-column prop="storeName" label="待测门店" min-width="155" show-overflow-tooltip />
                  <el-table-column prop="storeCode" label="编码" min-width="100" show-overflow-tooltip />
                  <el-table-column prop="city" label="城市" min-width="80" show-overflow-tooltip />
                  <el-table-column prop="region" label="大区" min-width="80" show-overflow-tooltip />
                  <el-table-column prop="basePrice" label="基准价（元）" min-width="105" align="right" />
                </el-table>
                <el-empty v-else description="无权查看本轮名单" :image-size="68" />
              </template>
              <el-table v-else-if="canTasks" v-loading="loadingTasks && !tasks.length" :data="tasks" :empty-text="taskEmptyText" row-key="taskId">
                <el-table-column prop="storeName" label="待测门店" min-width="155" show-overflow-tooltip />
                <el-table-column prop="visitorName" label="承接人" min-width="100" show-overflow-tooltip>
                  <template #default="{ row }">{{ row.visitorId ? row.visitorName || '—' : '—' }}</template>
                </el-table-column>
                <el-table-column label="任务状态" min-width="145">
                  <template #default="{ row }">
                    <el-tag size="small" :type="taskStage(row).type">{{ taskStage(row).label }}</el-tag>
                    <div v-if="taskProgressHint(row)" class="muted">{{ taskProgressHint(row) }}</div>
                  </template>
                </el-table-column>
                <el-table-column v-if="canQueryTask || canDispatch" label="操作" :width="canDispatch ? 240 : 80" align="center">
                  <template #default="{ row }">
                    <div class="task-row-actions">
                      <template v-if="isRunning && canDispatch">
                        <el-button
                          v-if="row.dispatchStage === 'awaiting_selection' && canSelect"
                          type="primary" link @click="openTaskAction('select', row)"
                        >确认承接人</el-button>
                        <el-button v-else-if="row.status === 'unassigned' && canInvite" type="primary" link @click="openTaskAction('invite', row)">
                          {{ row.dispatchStage === 'awaiting_reply' || row.dispatchStage === 'awaiting_selection' ? '继续邀请' : '派店' }}
                        </el-button>
                        <el-button v-if="canAdmit && row.canAdmit && row.status === 'gated' && row.visitorId" type="primary" link @click="admit(row)">准入</el-button>
                      </template>
                      <el-button v-if="canQueryTask" type="primary" link @click="openTaskAction('detail', row)">详情</el-button>
                      <el-button v-if="canDispatch" type="primary" link @click="openTaskAction('history', row)">邀请记录</el-button>
                    </div>
                  </template>
                </el-table-column>
              </el-table>
              <el-empty v-else description="无权查看本轮任务" :image-size="68" />
            </div>
            <div v-if="!isDraft && taskTotal > 0" class="project-pagination">
              <pagination v-model:page="pageNum" v-model:limit="pageSize" :total="taskTotal" />
            </div>
          </template>
        </SurfaceCard>
      </div>

      <Rounds
        v-if="canRounds && (canQueryRound || canCreateRound)"
        ref="roundActions"
        :project="project"
        embedded-actions-only
        @changed="loadOverview"
      />
      <el-drawer v-model="panelVisible" size="94%" append-to-body destroy-on-close :title="panelTitle" :before-close="beforeClosePanel" @closed="loadOverview">
        <Questionnaires v-if="panel === 'questionnaires'" :project="project" />
        <ProjectPapers v-else-if="panel === 'exams'" ref="papersRef" :project="project" />
        <Rounds v-else-if="panel === 'rounds'" :project="project" @changed="loadOverview">
          <template #actions="{ round }">
            <el-button v-if="round.status !== 'draft' && canTasks" link type="primary" @click="openRoundPanel('tasks', round)">调价</el-button>
            <el-button v-if="round.status === 'running' && canDispatch" link type="primary" @click="openRoundPanel('dispatch', round)">派店</el-button>
          </template>
        </Rounds>
        <Tasks v-else-if="panel === 'tasks' && selectedRound" :key="selectedRound.roundId" :round="selectedRound" @changed="loadOverview" />
        <Dispatch v-else-if="panel === 'dispatch' && selectedRound" :key="selectedRound.roundId" :round="selectedRound" @changed="refreshRound" />
      </el-drawer>
      <Tasks
        v-if="taskAction?.kind === 'detail'"
        :key="actionKey"
        :round="taskAction.round"
        :initial-detail="taskAction.task"
        @changed="refreshRound"
      />
      <Dispatch
        v-else-if="taskAction"
        :key="actionKey"
        :round="taskAction.round"
        :initial-task="taskAction.task"
        :mode="taskAction.kind"
        @changed="refreshRound"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, defineAsyncComponent, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ArrowDown, ArrowRight, Document } from '@element-plus/icons-vue';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { getProject, listProject } from '@/api/gs/project';
import { listRound, listRoundStores } from '@/api/gs/round';
import { listQuestionnaire } from '@/api/gs/questionnaire';
import { getPendingPriceCount, getTaskStatusCounts, listTask } from '@/api/gs/task';
import { markAdmission } from '@/api/gs/dispatch';
import type { RoundStoreVO, RoundVO } from '@/api/gs/round/types';
import type { ProjectVO } from '@/api/gs/project/types';
import type { QuestionnaireVO } from '@/api/gs/questionnaire/types';
import type { TaskVO } from '@/api/gs/task/types';
import { checkPermi } from '@/utils/permission';
import modal from '@/plugins/modal';
import Rounds from '../round/index.vue';
import { ROUND_STATUS, statusMeta } from '../round/status';
import { ask } from '../common/confirm';
import { allPages, countStatus, groupCount, groupQuestionnaires, TASK_GROUPS, taskProgressHint, taskStage, totalTasks } from './workspace';
import type { TaskCounts } from './workspace';

const ProjectPapers = defineAsyncComponent(() => import('../exam/ProjectPapers.vue'));
const Questionnaires = defineAsyncComponent(() => import('../questionnaire/index.vue'));
const Tasks = defineAsyncComponent(() => import('../task/index.vue'));
const Dispatch = defineAsyncComponent(() => import('../dispatch/index.vue'));
const props = defineProps<{ projectId: string }>();
defineEmits<{ back: [] }>();

const route = useRoute();
const router = useRouter();
const workspacePath = route.path;
const project = ref<ProjectVO>();
const loadingProject = ref(true);
const canQuestionnaires = computed(() => checkPermi(['gs:questionnaire:list']));
const canExams = computed(() => checkPermi(['gs:exam:list']));
const canRounds = computed(() => checkPermi(['gs:round:list']));
const canQueryRound = computed(() => checkPermi(['gs:round:query']));
const canCreateRound = computed(() =>
  project.value?.status === '0' && canRounds.value && canQuestionnaires.value &&
  checkPermi(['gs:round:add']) && checkPermi(['gs:questionnaire:query'])
);
const canTasks = computed(() => checkPermi(['gs:task:list']));
const canApprovePrice = computed(() => canTasks.value && checkPermi(['gs:task:priceApprove']));
const canQueryTask = computed(() => checkPermi(['gs:task:query']));
const canDispatch = computed(() => checkPermi(['gs:dispatch:list']));
const canInvite = computed(() => checkPermi(['gs:dispatch:invite']));
const canSelect = computed(() => checkPermi(['gs:dispatch:select']));
const canAdmit = computed(() => checkPermi(['gs:dispatch:admission']));
const taskGroups = computed(() => TASK_GROUPS.filter((group) => canDispatch.value || !group.dispatchOnly));
const roundActions = ref<{
  openCreate: (questionnaireId?: string) => void;
  openRoster: (round: RoundVO) => void;
}>();

const loadingOverview = ref(false);
const overviewError = ref(false);
const questionnaires = ref<QuestionnaireVO[]>([]);
const rounds = ref<RoundVO[]>([]);
const questionnairesLoaded = ref(false);
const roundsLoaded = ref(false);
const projectCounts = ref<TaskCounts>();
const runningCount = computed(() => rounds.value.filter((round) => round.status === 'running').length);
const projectTaskTotal = computed(() => totalTasks(projectCounts.value));
const projectProgress = computed(() => projectTaskTotal.value
  ? Math.round(100 * countStatus(projectCounts.value, 'released') / projectTaskTotal.value)
  : 0);
const questionnaireGroups = computed(() => groupQuestionnaires(questionnaires.value, rounds.value));
const defaultGroup = computed(() => questionnaireGroups.value.find((group) => group.rounds.length) ?? questionnaireGroups.value[0]);
const requestedRoundId = computed(() => typeof route.query.roundId === 'string' ? route.query.roundId : undefined);
const requestedQuestionnaireId = computed(() => typeof route.query.questionnaireId === 'string' ? route.query.questionnaireId : undefined);
const selectedRound = computed(() => {
  if (requestedRoundId.value) {
    return rounds.value.find((round) =>
      String(round.roundId) === requestedRoundId.value &&
      (requestedQuestionnaireId.value === undefined || String(round.questionnaireId) === requestedQuestionnaireId.value)
    );
  }
  if (requestedQuestionnaireId.value === undefined) return defaultGroup.value?.rounds[0];
});
const expandedId = computed(() => selectedRound.value ? String(selectedRound.value.questionnaireId) : (requestedQuestionnaireId.value ?? defaultGroup.value?.id));
const expandedGroup = computed(() => questionnaireGroups.value.find((group) => group.id === expandedId.value));
const emptyDetail = computed(() => {
  if (loadingOverview.value) return '正在加载审查轮次';
  if (!canRounds.value) return '无权查看审查轮次';
  if (requestedRoundId.value) return '该轮次不属于当前项目或不可查看';
  if (expandedGroup.value && !expandedGroup.value.rounds.length) return '此问卷暂无审查轮次';
  if (!questionnaireGroups.value.length) return '暂无项目问卷和审查轮次';
  return '选择一个轮次，查看门店与任务进度';
});
const isDraft = computed(() => selectedRound.value?.status === 'draft');
const isRunning = computed(() => selectedRound.value?.status === 'running');

type Panel = 'questionnaires' | 'exams' | 'rounds' | 'tasks' | 'dispatch';
const panelTitles: Record<Panel, string> = {
  questionnaires: '管理问卷',
  exams: '管理考试',
  rounds: '管理轮次',
  tasks: '任务管理',
  dispatch: '派店'
};
const panel = computed<Panel | undefined>(() => {
  if (route.path !== workspacePath || String(route.query.projectId) !== props.projectId) return;
  const name = route.query.tab;
  if (name === 'questionnaires' && canQuestionnaires.value) return name;
  if (name === 'exams' && canExams.value) return name;
  if (name === 'rounds' && canRounds.value) return name;
  if (name === 'tasks' && selectedRound.value && !isDraft.value && canTasks.value) return name;
  if (name === 'dispatch' && isRunning.value && canDispatch.value) return name;
});
const panelTitle = computed(() => panel.value ? panelTitles[panel.value] : '');
const panelVisible = computed({
  get: () => !!panel.value,
  set: (visible) => { if (!visible) setPanel(undefined, true); }
});

// 试卷有未保存的修改时，关抽屉前先确认
const papersRef = ref<{ confirmLeave: () => Promise<boolean> }>();
async function beforeClosePanel(done: () => void) {
  if (panel.value !== 'exams' || !papersRef.value || (await papersRef.value.confirmLeave())) done();
}

function setPanel(name?: Panel, replace = false) {
  const location = { path: workspacePath, query: { ...route.query, projectId: props.projectId, tab: name } };
  void (replace ? router.replace(location) : router.push(location));
}

function chooseRound(round: RoundVO, tab?: Panel) {
  void router.push({
    path: workspacePath,
    query: { projectId: props.projectId, questionnaireId: String(round.questionnaireId), roundId: String(round.roundId), tab }
  });
}

function toggleQuestionnaire(id: string) {
  void router.push({
    path: workspacePath,
    query: { projectId: props.projectId, questionnaireId: expandedId.value === id ? '' : id }
  });
}

function openRoundPanel(name: 'tasks' | 'dispatch', round = selectedRound.value) {
  if (round && String(round.projectId) === props.projectId) chooseRound(round, name);
}

type TaskAction = 'detail' | 'invite' | 'select' | 'history';
const taskAction = ref<{ kind: TaskAction; task: TaskVO; round: RoundVO }>();
const actionKey = ref(0);

function openTaskAction(kind: TaskAction, task: TaskVO) {
  const round = selectedRound.value;
  if (!round || String(task.roundId) !== String(round.roundId)) return;
  actionKey.value++;
  taskAction.value = { kind, task, round };
}

async function admit(task: TaskVO) {
  const { roundId, visitorId, visitorName, storeName } = task;
  if (!visitorId || !task.canAdmit || !canAdmit.value || !isRunning.value || String(roundId) !== String(selectedRound.value?.roundId)) return;
  const message = `确认「${storeName}」的访问员「${visitorName || visitorId}」准入通过吗？请确认该访问员已通过本轮培训考试，准入通过且实名认证完成后将开放任务。`;
  if (!(await ask(modal.confirm(message)))) return;
  await markAdmission({ roundId, visitorId });
  modal.msgSuccess('已标记准入通过');
  refreshRound();
}

const stores = ref<RoundStoreVO[]>([]);
const tasks = ref<TaskVO[]>([]);
const roundCounts = ref<TaskCounts>();
const pendingPriceCount = ref<number>();
const taskFilter = ref('all');
const pendingPriceOnly = computed(() => canApprovePrice.value && taskFilter.value === 'pendingPrice');
const pageNum = ref(1);
const pageSize = ref(10);
const taskTotal = ref(0);
const loadingRound = ref(false);
const loadingTasks = ref(false);
const roundError = ref(false);
const taskError = ref(false);
const taskEmptyText = computed(() => {
  if (taskError.value) return '任务加载失败';
  if (pendingPriceOnly.value) return '本轮暂无待审批的调价申请';
  return taskFilter.value === 'all' ? '本轮尚未生成任务' : '本轮暂无该状态的任务';
});

function chooseTaskFilter(filter: string) {
  pageNum.value = 1;
  taskFilter.value = filter;
}

let disposed = false;
let overviewRequest = 0;
let roundRequest = 0;
let tasksRequest = 0;
let refreshTimer: number;
onBeforeUnmount(() => {
  disposed = true;
  window.clearInterval(refreshTimer);
  window.removeEventListener('focus', refreshVisibleRound);
  document.removeEventListener('visibilitychange', refreshVisibleRound);
});

async function loadOverview() {
  if (!project.value || disposed) return;
  const requestId = ++overviewRequest;
  loadingOverview.value = true;
  overviewError.value = false;
  const requestedProjectId = props.projectId;
  const [papersResult, roundsResult, countsResult] = await Promise.allSettled([
    canQuestionnaires.value && allPages(
      (pageNum, pageSize) => listQuestionnaire({ pageNum, pageSize, projectId: requestedProjectId }),
      () => requestId === overviewRequest && !disposed
    ),
    canRounds.value && allPages(
      (pageNum, pageSize) => listRound({ pageNum, pageSize, projectId: requestedProjectId }),
      () => requestId === overviewRequest && !disposed
    ),
    canTasks.value && getTaskStatusCounts(requestedProjectId)
  ]);
  if (disposed || requestId !== overviewRequest) return;
  questionnairesLoaded.value = papersResult.status === 'fulfilled' && !!papersResult.value;
  questionnaires.value = papersResult.status === 'fulfilled' && papersResult.value
    ? papersResult.value.filter((row) => String(row.projectId) === requestedProjectId)
    : [];
  roundsLoaded.value = roundsResult.status === 'fulfilled' && !!roundsResult.value;
  rounds.value = roundsResult.status === 'fulfilled' && roundsResult.value
    ? roundsResult.value.filter((row) => String(row.projectId) === requestedProjectId)
    : [];
  projectCounts.value = countsResult.status === 'fulfilled' && countsResult.value ? countsResult.value.data : undefined;
  overviewError.value = [papersResult, roundsResult, countsResult].some((result) => result.status === 'rejected');
  loadingOverview.value = false;
}

async function loadRoundMetadata(background = false) {
  const requestId = ++roundRequest;
  roundError.value = false;
  loadingRound.value = false;
  if (!background) {
    stores.value = [];
    roundCounts.value = undefined;
    pendingPriceCount.value = undefined;
  }
  const round = selectedRound.value;
  if (!round) return;
  loadingRound.value = true;
  const roundId = round.roundId;
  try {
    if (round.status === 'draft' && canQueryRound.value) {
      const res = await listRoundStores(roundId);
      if (!disposed && requestId === roundRequest) stores.value = res.data ?? [];
    } else if (round.status !== 'draft' && canTasks.value) {
      const [counts, pending] = await Promise.allSettled([
        canDispatch.value ? getTaskStatusCounts(props.projectId, roundId, true) : getTaskStatusCounts(props.projectId, roundId),
        canApprovePrice.value && getPendingPriceCount({ projectId: props.projectId, roundId })
      ]);
      if (disposed || requestId !== roundRequest) return;
      if (counts.status === 'fulfilled') roundCounts.value = counts.value.data;
      pendingPriceCount.value = pending.status === 'fulfilled' && pending.value ? Number(pending.value.data) : undefined;
      roundError.value = counts.status === 'rejected' || pending.status === 'rejected';
    }
  } catch {
    if (requestId === roundRequest && !disposed) roundError.value = true;
  } finally {
    if (requestId === roundRequest && !disposed) loadingRound.value = false;
  }
}

async function loadTasks(background = false) {
  const requestId = ++tasksRequest;
  if (!background) tasks.value = [];
  taskError.value = false;
  loadingTasks.value = false;
  const round = selectedRound.value;
  if (!round || round.status === 'draft' || !canTasks.value) return;
  loadingTasks.value = true;
  const statuses = taskGroups.value.find((group) => group.name === taskFilter.value)?.statuses?.join(',');
  try {
    const res = await listTask({
      projectId: props.projectId, roundId: round.roundId, pageNum: pageNum.value, pageSize: pageSize.value, statuses,
      ...(pendingPriceOnly.value ? { pendingPriceApproval: true } : {}),
      ...(canDispatch.value ? { dispatchProgress: true } : {})
    });
    if (disposed || requestId !== tasksRequest) return;
    taskTotal.value = Number(res.total);
    const lastPage = Math.max(1, Math.ceil(taskTotal.value / pageSize.value));
    if (pageNum.value > lastPage) {
      pageNum.value = lastPage;
      return;
    }
    tasks.value = res.rows.filter((row) => String(row.roundId) === String(round.roundId));
  } catch {
    if (!disposed && requestId === tasksRequest) {
      if (!background) taskTotal.value = 0;
      taskError.value = true;
    }
  } finally {
    if (!disposed && requestId === tasksRequest) loadingTasks.value = false;
  }
}

function refreshRound() {
  void loadRoundMetadata();
  void loadTasks();
}

// 只更新当前轮次计数和当前页。弹窗独立持有正在操作的任务，不重建问卷树或抽屉。
function refreshVisibleRound() {
  if (disposed || document.hidden || route.path !== workspacePath || panelVisible.value || !isRunning.value ||
      !canTasks.value || (!canDispatch.value && !canApprovePrice.value) || loadingRound.value || loadingTasks.value) return;
  void loadRoundMetadata(true);
  void loadTasks(true);
}

watch(() => selectedRound.value?.roundId, () => {
  taskFilter.value = 'all';
  pageNum.value = 1;
  taskTotal.value = 0;
  taskAction.value = undefined;
});
watch(selectedRound, () => loadRoundMetadata());
watch([selectedRound, taskFilter, pageNum, pageSize], () => loadTasks());

onMounted(async () => {
  refreshTimer = window.setInterval(refreshVisibleRound, 30000);
  window.addEventListener('focus', refreshVisibleRound);
  document.addEventListener('visibilitychange', refreshVisibleRound);
  try {
    if (!/^\d{1,19}$/.test(props.projectId)) return;
    if (checkPermi(['gs:project:query'])) {
      const result = await getProject(props.projectId);
      if (!disposed && String(result.data?.projectId) === props.projectId) project.value = result.data;
    } else {
      for (let pageNum = 1; !disposed; pageNum++) {
        const { rows, total } = await listProject({ pageNum, pageSize: 100 });
        if (disposed) return;
        project.value = rows.find((row) => String(row.projectId) === props.projectId);
        if (project.value || !rows.length || pageNum * 100 >= total) break;
      }
    }
    if (project.value && !disposed) void loadOverview();
  } catch {
    // 请求层显示失败原因。此处保留返回项目列表入口。
  } finally {
    if (!disposed) loadingProject.value = false;
  }
});
</script>

<style scoped>
.project-workspace {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
  min-width: 0;
  container-type: inline-size;
}
.project-workspace .project-header {
  flex-shrink: 0;
  align-items: center;
  gap: var(--space-3, 12px);
  margin-bottom: var(--space-4, 16px);
}
.project-header :deep(.text) {
  min-width: 4em;
  max-width: 25%;
}
.project-header :deep(h1) {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 20px;
}
.project-header :deep(.actions) {
  display: contents;
}
.project-actions {
  display: flex;
  flex-shrink: 0;
  gap: 8px;
  margin-left: auto;
}
.project-actions .el-button + .el-button,
.round-actions .el-button + .el-button,
.task-filters .el-button + .el-button {
  margin-left: 0;
}
.project-summary {
  display: flex;
  flex: 1 0 auto;
  align-items: center;
  gap: 8px clamp(12px, 1.5cqi, 28px);
  border-left: 1px solid var(--el-border-color);
  padding-left: var(--space-4, 16px);
  color: var(--text-muted);
  font-size: 13px;
  white-space: nowrap;
}
.project-summary strong {
  color: var(--text-primary);
  font-size: 16px;
}
.project-progress {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1 1 180px;
  max-width: 380px;
}
.project-progress .el-progress {
  flex: 1;
  min-width: 80px;
}
.project-progress :deep(.el-progress__text) {
  min-width: 0;
}
.panel-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2, 8px);
  margin-bottom: var(--space-2, 8px);
}
.muted {
  color: var(--text-muted);
  font-size: 13px;
}
.project-panels {
  display: grid;
  grid-template-columns: minmax(240px, 29%) minmax(0, 1fr);
  gap: var(--space-3);
  flex: 1;
  min-height: 380px;
}
.workspace-panel {
  padding: var(--space-4);
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
}
.workspace-panel h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}
.panel-scroll {
  min-height: 0;
  overflow: auto;
  flex: 1;
}
.questionnaire-item {
  border-top: 1px solid var(--el-border-color-lighter);
}
.questionnaire-node,
.round-node {
  display: flex;
  width: 100%;
  gap: var(--space-2, 8px);
  align-items: center;
  padding: var(--space-3, 12px) var(--space-2, 8px);
  border: 0;
  border-radius: var(--el-border-radius-base);
  background: transparent;
  color: var(--text-primary);
  text-align: left;
  cursor: pointer;
}
.questionnaire-node .muted,
.questionnaire-node .el-icon {
  flex-shrink: 0;
}
.tree-label {
  flex: 1;
  min-width: 0;
  overflow-wrap: anywhere;
}
.questionnaire-node:hover,
.round-node:hover {
  background: var(--el-fill-color-light);
}
.round-node[aria-pressed="true"] {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}
.round-branch {
  padding-left: var(--space-3, 12px);
  margin-bottom: var(--space-2, 8px);
}
.round-empty {
  padding: var(--space-2, 8px);
}
.round-heading,
.round-actions,
.round-meta,
.task-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2, 8px);
  min-width: 0;
}
.round-meta {
  column-gap: var(--space-4, 16px);
}
.task-filters,
.store-heading {
  margin: var(--space-4, 16px) 0 var(--space-2, 8px);
}
.store-heading {
  font-size: 14px;
}
.detail-empty {
  flex: 1;
}
.task-row-actions {
  display: flex;
  align-items: center;
  justify-content: center;
}
.project-pagination {
  display: flex;
  justify-content: flex-end;
  overflow: auto;
}
@container (max-width: 1160px) {
  .project-actions .el-button {
    padding-inline: 6px;
  }
}
@container (max-width: 1040px) {
  .project-actions :deep(.el-icon) {
    display: none;
  }
  .project-actions :deep(.el-button span) {
    margin: 0;
  }
  .project-summary {
    gap: 8px;
    padding-left: 8px;
  }
  .project-summary strong {
    font-size: 14px;
  }
}
@container (max-width: 920px) {
  .project-workspace .project-header,
  .project-actions,
  .project-summary {
    flex-wrap: wrap;
  }
  .project-header :deep(.text) {
    max-width: max(100px, 100% - 340px);
  }
  .project-actions {
    flex-shrink: 1;
  }
  .project-summary {
    order: 1;
    flex: 1 1 100%;
    border: 0;
    padding: 0;
  }
}
@media (max-width: 920px) {
  .project-panels {
    flex: none;
    min-height: 0;
  }
  .panel-scroll {
    max-height: 50vh;
  }
}
@media (max-width: 650px) {
  .project-panels {
    grid-template-columns: minmax(0, 1fr);
  }
  .workspace-panel:not(:last-child) .panel-scroll {
    max-height: 35vh;
  }
}
</style>
