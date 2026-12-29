<template>
  <div class="project-workspace">
    <header class="page-header project-header">
      <div class="project-title">
        <el-button icon="ArrowLeft" aria-label="返回项目列表" title="返回项目列表" @click="$emit('back')" />
        <h1>{{ project?.projectName || '项目详情' }}</h1>
        <el-tag v-if="project" size="small" :type="project.status === '1' ? 'info' : 'primary'">{{
          project.status === '1' ? '已归档' : '进行中'
        }}</el-tag>
      </div>
      <div v-if="project" v-loading="loadingOverview" class="project-summary">
        <span
          >项目问卷 <strong>{{ canQuestionnaires && questionnairesLoaded ? questionnaires.length + ' 份' : '—' }}</strong></span
        >
        <span
          >审查轮次 <strong>{{ roundsLoaded ? rounds.length + ' 轮' : '—' }}</strong></span
        >
        <span
          >执行中轮次 <strong>{{ roundsLoaded ? runningCount + ' 轮' : '—' }}</strong></span
        >
        <div class="project-progress" aria-label="项目任务进度">
          <template v-if="projectTaskTotal">
            <span
              >已放行 <strong>{{ countStatus(projectCounts, 'released') }} / {{ projectTaskTotal }}</strong></span
            >
            <el-progress :percentage="projectProgress" :stroke-width="8" />
          </template>
          <span v-else>{{ !canTasks ? '无权查看任务' : projectCounts ? '暂无单店任务' : '—' }}</span>
        </div>
      </div>
    </header>
    <el-skeleton v-if="loadingProject" animated :rows="4" />
    <el-empty v-else-if="!project" description="项目不存在或没有查看权限" />
    <template v-else>
      <el-alert v-if="overviewError" class="mb-2" type="warning" show-icon :closable="false" title="部分项目数据加载失败">
        <el-button link type="primary" @click="loadOverview">重新加载</el-button>
      </el-alert>
      <nav class="project-tabs" aria-label="项目功能">
        <button type="button" :aria-current="workspaceTab === 'tasks' ? 'page' : undefined" @click="selectWorkspaceTab('tasks')">
          <el-icon><List /></el-icon>轮次与任务
        </button>
        <button
          v-if="canQuestionnaires"
          type="button"
          :aria-current="workspaceTab === 'questionnaires' ? 'page' : undefined"
          @click="selectWorkspaceTab('questionnaires')"
        >
          <el-icon><Document /></el-icon>项目问卷
          <span v-if="questionnairesLoaded" class="muted">{{ questionnaires.length }}</span>
        </button>
        <button v-if="canExams" type="button" :aria-current="workspaceTab === 'exams' ? 'page' : undefined" @click="selectWorkspaceTab('exams')">
          <el-icon><EditPen /></el-icon>项目考试
        </button>
      </nav>
      <div v-show="workspaceTab === 'tasks'" class="project-panels">
        <SurfaceCard class="workspace-panel">
          <div class="panel-heading round-list-heading">
            <h2>
              项目轮次 <span v-if="roundsLoaded" class="muted">{{ rounds.length }}</span>
            </h2>
            <div class="round-list-actions">
              <el-button
                v-if="canCreateRound"
                link
                type="primary"
                icon="Plus"
                aria-label="创建审查轮次"
                title="创建审查轮次"
                @click="roundActions?.openCreate(selectedRound?.questionnaireId)"
                >创建</el-button
              >
              <el-button v-if="canRounds" link @click="setPanel('rounds')">管理轮次</el-button>
            </div>
          </div>
          <div class="panel-scroll" v-loading="loadingOverview">
            <el-empty v-if="!displayRounds.length" :image-size="68" :description="canRounds ? '暂无审查轮次' : '无权查看审查轮次'" />
            <button
              v-for="round in displayRounds"
              :key="round.roundId"
              type="button"
              class="round-node"
              :aria-pressed="selectedRound === round"
              @click="chooseRound(round)"
            >
              <span class="round-title">
                <strong>{{ round.roundName }}</strong>
                <el-tag size="small" :type="statusMeta(ROUND_STATUS, round.status).type">{{ statusMeta(ROUND_STATUS, round.status).label }}</el-tag>
              </span>
              <span class="muted round-node-meta">{{ round.startDate }} 至 {{ round.endDate }} · {{ round.storeCount }} 家门店</span>
              <span v-if="selectedRound === round && roundCounts && !isDraft" class="round-node-progress">
                <el-progress :percentage="roundProgress" :show-text="false" />
                <span class="muted">{{ countStatus(roundCounts, 'released') }}/{{ totalTasks(roundCounts) }}</span>
              </span>
            </button>
          </div>
        </SurfaceCard>

        <SurfaceCard class="workspace-panel">
          <el-empty v-if="!selectedRound" class="detail-empty" :image-size="90" :description="emptyDetail" />
          <template v-else>
            <div class="panel-heading round-header">
              <div class="round-heading">
                <h2>{{ selectedRound.roundName }}</h2>
                <el-tag :type="statusMeta(ROUND_STATUS, selectedRound.status).type">{{
                  statusMeta(ROUND_STATUS, selectedRound.status).label
                }}</el-tag>
              </div>
              <div class="round-actions">
                <el-button v-if="canQueryRound" @click="roundActions?.openRoster(selectedRound)">{{ isDraft ? '配置门店' : '名单' }}</el-button>
                <el-button v-if="!isDraft && canTasks" @click="openRoundPanel('tasks')">调价</el-button>
                <el-dropdown v-if="roundMenu.length" trigger="click" @command="runRoundCommand">
                  <el-button
                    >更多<el-icon class="el-icon--right"><ArrowDown /></el-icon
                  ></el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item v-for="item in roundMenu" :key="item.command" :command="item.command">{{ item.label }}</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
                <el-button v-if="canPublishRound" type="primary" @click="roundActions?.publish(selectedRound)">发布轮次</el-button>
                <el-button v-if="isRunning && canDispatch" type="primary" icon="Position" @click="openRoundPanel('dispatch')">派店</el-button>
              </div>
            </div>
            <div class="round-meta muted">
              <span
                ><el-icon><Document /></el-icon>{{ selectedRound.questionnaireName || selectedQuestionnaireName || '问卷信息不可用' }} ·
                {{ selectedRound.versionNo ? 'v' + selectedRound.versionNo : '版本不可用' }} {{ selectedRound.versionName }}</span
              >
              <span
                ><el-icon><Calendar /></el-icon>{{ selectedRound.startDate }} 至 {{ selectedRound.endDate }}</span
              >
              <span
                ><el-icon><Shop /></el-icon>{{ selectedRound.storeCount }} 家门店</span
              >
            </div>
            <div v-if="!isDraft && canTasks" class="task-filters" aria-label="本轮任务状态">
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
                >待调价审批 {{ pendingPriceCount ?? '—' }}</el-button
              >
            </div>
            <div v-if="isDraft ? canQueryRound : canTasks" class="task-list-heading">
              <h3>
                {{ isDraft ? '待测门店名单' : '单店任务' }}
                <span class="muted">共 {{ isDraft ? filteredStores.length : taskTotal }} {{ isDraft ? '家' : '条' }}</span>
              </h3>
              <form class="task-search" @submit.prevent="applyTaskSearch">
                <el-input v-model="keywordDraft" placeholder="搜索门店名称 / 编码" clearable aria-label="搜索门店名称或编码" @clear="applyTaskSearch">
                  <template #prefix
                    ><el-icon><Search /></el-icon
                  ></template>
                </el-input>
                <el-button native-type="submit">搜索</el-button>
                <el-button icon="Refresh" aria-label="刷新" title="刷新" @click="refreshRound" />
              </form>
            </div>
            <el-alert v-if="roundError || taskError" type="warning" show-icon :closable="false" title="轮次明细加载失败">
              <el-button link type="primary" @click="refreshRound">重新加载</el-button>
            </el-alert>
            <div class="panel-scroll detail-scroll">
              <template v-if="isDraft">
                <el-table
                  v-if="canQueryRound"
                  v-loading="loadingRound"
                  :data="filteredStores"
                  :empty-text="roundError ? '名单加载失败' : keyword ? '暂无符合条件的门店' : '尚未配置待测门店'"
                  row-key="id"
                >
                  <el-table-column label="门店" min-width="172">
                    <template #default="{ row }"
                      ><div class="store-cell">
                        <strong>{{ row.storeName || '—' }}</strong
                        ><span class="muted">{{ row.storeCode || '—' }}</span>
                      </div></template
                    >
                  </el-table-column>
                  <el-table-column prop="city" label="城市" min-width="80" show-overflow-tooltip />
                  <el-table-column prop="region" label="大区" min-width="80" show-overflow-tooltip />
                  <el-table-column prop="basePrice" label="基准价（元）" min-width="105" align="right" />
                </el-table>
                <el-empty v-else description="无权查看本轮名单" :image-size="68" />
              </template>
              <el-table v-else-if="canTasks" v-loading="loadingTasks && !tasks.length" :data="tasks" :empty-text="taskEmptyText" row-key="taskId">
                <el-table-column label="门店" min-width="176">
                  <template #default="{ row }"
                    ><div class="store-cell">
                      <strong>{{ row.storeName || '—' }}</strong
                      ><span class="muted">{{ row.storeCode || '—' }}</span>
                    </div></template
                  >
                </el-table-column>
                <el-table-column prop="visitorName" label="承接人" min-width="118" show-overflow-tooltip>
                  <template #default="{ row }">{{ row.visitorId ? row.visitorName || '—' : '—' }}</template>
                </el-table-column>
                <el-table-column label="任务状态" min-width="112">
                  <template #default="{ row }">
                    <el-tag size="small" :type="taskStage(row).type">{{ taskStage(row).label }}</el-tag>
                    <div v-if="taskProgressHint(row)" class="muted">{{ taskProgressHint(row) }}</div>
                  </template>
                </el-table-column>
                <el-table-column v-if="canQueryTask || canDispatch" label="操作" :min-width="canDispatch ? 190 : 80">
                  <template #default="{ row }">
                    <div class="task-row-actions">
                      <template v-if="isRunning && canDispatch">
                        <el-button
                          v-if="row.dispatchStage === 'awaiting_selection' && canSelect"
                          type="primary"
                          link
                          @click="openTaskAction('select', row)"
                          >确认承接人</el-button
                        >
                        <el-button v-else-if="row.status === 'unassigned' && canInvite" type="primary" link @click="openTaskAction('invite', row)">
                          {{ row.dispatchStage === 'awaiting_reply' || row.dispatchStage === 'awaiting_selection' ? '继续邀请' : '发送邀请' }}
                        </el-button>
                        <el-button v-if="canAdmit && row.canAdmit && row.status === 'gated' && row.visitorId" type="primary" link @click="admit(row)"
                          >准入</el-button
                        >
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

      <div v-if="workspaceTab === 'questionnaires'" class="project-tab-content"><Questionnaires :project="project" /></div>
      <SurfaceCard v-else-if="workspaceTab === 'exams'" class="project-tab-content"><ProjectPapers ref="papersRef" :project="project" /></SurfaceCard>

      <Rounds v-if="canRounds" ref="roundActions" :project="project" embedded-actions-only @created="selectCreatedRound" @changed="loadOverview" />
      <el-drawer v-model="panelVisible" size="94%" append-to-body destroy-on-close :title="panelTitle" @closed="loadOverview">
        <Rounds v-if="panel === 'rounds'" :project="project" @created="selectCreatedRound" @changed="loadOverview">
          <template #actions="{ round }">
            <el-button v-if="round.status !== 'draft' && canTasks" link type="primary" @click="openRoundPanel('tasks', round)">调价</el-button>
            <el-button v-if="round.status === 'running' && canDispatch" link type="primary" @click="openRoundPanel('dispatch', round)"
              >派店</el-button
            >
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
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router';
import { ArrowDown, Calendar, Document, EditPen, List, Search, Shop } from '@element-plus/icons-vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { useDynamicTenantStore } from '@/store/modules/dynamicTenant';
import { useUserStore } from '@/store/modules/user';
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
import { allPages, countStatus, groupCount, TASK_GROUPS, taskProgressHint, taskStage, totalTasks } from './workspace';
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
const userStore = useUserStore();
const dynamicTenant = useDynamicTenantStore();
const roundPreferenceKey = computed(() => {
  const tenantId = dynamicTenant.tenantId || userStore.tenantId;
  return userStore.userId && tenantId ? `gs-project-round:${tenantId}:${userStore.userId}:${props.projectId}` : undefined;
});
function readRoundPreference() {
  try {
    return roundPreferenceKey.value ? (sessionStorage.getItem(roundPreferenceKey.value) ?? undefined) : undefined;
  } catch {
    return undefined;
  }
}
const rememberedRoundId = ref(readRoundPreference());
watch(roundPreferenceKey, () => {
  rememberedRoundId.value = readRoundPreference();
});
const project = ref<ProjectVO>();
const loadingProject = ref(true);
const canQuestionnaires = computed(() => checkPermi(['gs:questionnaire:list']));
const canExams = computed(() => checkPermi(['gs:exam:list']));
const canRounds = computed(() => checkPermi(['gs:round:list']));
const canQueryRound = computed(() => checkPermi(['gs:round:query']));
const canCreateRound = computed(
  () =>
    project.value?.status === '0' &&
    canRounds.value &&
    canQuestionnaires.value &&
    checkPermi(['gs:round:add']) &&
    checkPermi(['gs:questionnaire:query'])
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
  openCreate: (questionnaireId?: string | number) => void;
  openRoster: (round: RoundVO) => void;
  openEdit: (round: RoundVO) => void;
  publish: (round: RoundVO) => void;
  closeRound: (round: RoundVO) => void;
  finishRound: (round: RoundVO) => void;
  removeRound: (round: RoundVO) => void;
  openChangeExam: (round: RoundVO) => void;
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
const projectProgress = computed(() =>
  projectTaskTotal.value ? Math.round((100 * countStatus(projectCounts.value, 'released')) / projectTaskTotal.value) : 0
);
// 当前执行中的轮次优先，其次收尾、草稿、完结。相同状态内按开始日期倒序。
const roundOrder: Record<string, number> = { running: 0, closing: 1, draft: 2, finished: 3 };
const displayRounds = computed(() =>
  [...rounds.value].sort((a, b) => (roundOrder[a.status] ?? 4) - (roundOrder[b.status] ?? 4) || (b.startDate || '').localeCompare(a.startDate || ''))
);
const requestedRoundId = computed(() => (typeof route.query.roundId === 'string' ? route.query.roundId : undefined));
const requestedQuestionnaireId = computed(() => (typeof route.query.questionnaireId === 'string' ? route.query.questionnaireId : undefined));
const selectedRound = computed(() => {
  if (requestedRoundId.value) {
    return rounds.value.find(
      (round) =>
        String(round.roundId) === requestedRoundId.value &&
        (requestedQuestionnaireId.value === undefined || String(round.questionnaireId) === requestedQuestionnaireId.value)
    );
  }
  if (requestedQuestionnaireId.value !== undefined && requestedQuestionnaireId.value !== '') {
    return displayRounds.value.find((round) => String(round.questionnaireId) === requestedQuestionnaireId.value);
  }
  if (requestedQuestionnaireId.value === '') return undefined;
  return displayRounds.value.find((round) => String(round.roundId) === rememberedRoundId.value) ?? displayRounds.value[0];
});
const selectedQuestionnaireName = computed(
  () => questionnaires.value.find((paper) => String(paper.questionnaireId) === String(selectedRound.value?.questionnaireId))?.questionnaireName
);
const emptyDetail = computed(() => {
  if (loadingOverview.value) return '正在加载审查轮次';
  if (!canRounds.value) return '无权查看审查轮次';
  if (requestedRoundId.value) return '该轮次不属于当前项目或不可查看';
  if (requestedQuestionnaireId.value) return '此问卷暂无审查轮次';
  if (!displayRounds.value.length) return '暂无审查轮次';
  return '选择一个轮次，查看门店与任务进度';
});
const isDraft = computed(() => selectedRound.value?.status === 'draft');
const isRunning = computed(() => selectedRound.value?.status === 'running');
const canPublishRound = computed(() => isDraft.value && project.value?.status === '0' && checkPermi(['gs:round:publish']));
type RoundCommand = 'openEdit' | 'closeRound' | 'finishRound' | 'removeRound' | 'openChangeExam';
const roundMenu = computed(() => {
  const round = selectedRound.value;
  const items: { command: RoundCommand; label: string }[] = [];
  if (!round || !canRounds.value) return items;
  if (isDraft.value) {
    if (project.value?.status === '0' && canQuestionnaires.value && checkPermi(['gs:questionnaire:query']) && checkPermi(['gs:round:edit']))
      items.push({ command: 'openEdit', label: '修改轮次' });
    if (checkPermi(['gs:round:remove'])) items.push({ command: 'removeRound', label: '删除轮次' });
  }
  if (round.admissionRequired && (round.status === 'running' || round.status === 'closing') && checkPermi(['gs:round:edit']))
    items.push({ command: 'openChangeExam', label: '更换考试' });
  if (round.status === 'running' && checkPermi(['gs:round:status'])) items.push({ command: 'closeRound', label: '收尾' });
  if (round.status === 'closing' && checkPermi(['gs:round:status'])) items.push({ command: 'finishRound', label: '完结' });
  return items;
});
function runRoundCommand(command: RoundCommand) {
  if (selectedRound.value && roundMenu.value.some((item) => item.command === command)) roundActions.value?.[command](selectedRound.value);
}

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
  return undefined;
});
const panelTitle = computed(() => (panel.value ? panelTitles[panel.value] : ''));
const workspaceTab = computed(() => (panel.value === 'questionnaires' || panel.value === 'exams' ? panel.value : 'tasks'));
const panelVisible = computed({
  get: () => !!panel.value && workspaceTab.value === 'tasks',
  set: (visible) => {
    if (!visible) setPanel(undefined, true);
  }
});

// 试卷编辑中的未保存内容在切换页签、项目或离开路由时沿用原确认流程。
const papersRef = ref<{ confirmLeave: () => Promise<boolean> }>();
const confirmExamLeave = () => (workspaceTab.value !== 'exams' || !papersRef.value ? true : papersRef.value.confirmLeave());
onBeforeRouteLeave(() => confirmExamLeave());
onBeforeRouteUpdate((to) => {
  if (to.query.tab !== 'exams' || String(to.query.projectId) !== props.projectId) return confirmExamLeave();
  return true;
});
function selectWorkspaceTab(tab: 'tasks' | 'questionnaires' | 'exams') {
  if (workspaceTab.value !== tab) setPanel(tab === 'tasks' ? undefined : tab);
}

function setPanel(name?: Panel, replace = false) {
  const location = { path: workspacePath, query: { ...route.query, projectId: props.projectId, tab: name } };
  void (replace ? router.replace(location) : router.push(location));
}

function chooseRound(round: RoundVO, tab?: Panel) {
  if (String(round.projectId) !== props.projectId) return;
  rememberedRoundId.value = String(round.roundId);
  try {
    if (roundPreferenceKey.value) sessionStorage.setItem(roundPreferenceKey.value, rememberedRoundId.value);
  } catch {
    // 隐私模式禁用会话存储时，仍通过当前路由切换轮次。
  }
  void router.push({
    path: workspacePath,
    query: { projectId: props.projectId, questionnaireId: String(round.questionnaireId), roundId: String(round.roundId), tab }
  });
}

function selectCreatedRound(round: RoundVO) {
  // 名单由创建轮次的子组件打开。保留管理抽屉，避免切换路由时销毁名单。
  if (disposed || route.path !== workspacePath || String(route.query.projectId) !== props.projectId) return;
  chooseRound(round, panel.value === 'rounds' ? 'rounds' : undefined);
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
const roundProgress = computed(() =>
  totalTasks(roundCounts.value) ? Math.round((100 * countStatus(roundCounts.value, 'released')) / totalTasks(roundCounts.value)) : 0
);
const pendingPriceCount = ref<number>();
const taskFilter = ref('all');
const keywordDraft = ref('');
const keyword = ref('');
const filteredStores = computed(() => {
  const term = keyword.value.toLowerCase();
  return term
    ? stores.value.filter((store) => [store.storeName, store.storeCode].some((value) => value?.toLowerCase().includes(term)))
    : stores.value;
});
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
  if (keyword.value) return '暂无符合条件的任务';
  if (pendingPriceOnly.value) return '本轮暂无待审批的调价申请';
  return taskFilter.value === 'all' ? '本轮尚未生成任务' : '本轮暂无该状态的任务';
});

function chooseTaskFilter(filter: string) {
  pageNum.value = 1;
  taskFilter.value = filter;
}
function applyTaskSearch() {
  const next = keywordDraft.value.trim();
  if (keyword.value === next && pageNum.value === 1) {
    if (!isDraft.value) void loadTasks();
    return;
  }
  pageNum.value = 1;
  keyword.value = next;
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
    canQuestionnaires.value &&
      allPages(
        (pageNum, pageSize) => listQuestionnaire({ pageNum, pageSize, projectId: requestedProjectId }),
        () => requestId === overviewRequest && !disposed
      ),
    canRounds.value &&
      allPages(
        (pageNum, pageSize) => listRound({ pageNum, pageSize, projectId: requestedProjectId }),
        () => requestId === overviewRequest && !disposed
      ),
    canTasks.value && getTaskStatusCounts(requestedProjectId)
  ]);
  if (disposed || requestId !== overviewRequest) return;
  questionnairesLoaded.value = papersResult.status === 'fulfilled' && !!papersResult.value;
  questionnaires.value =
    papersResult.status === 'fulfilled' && papersResult.value ? papersResult.value.filter((row) => String(row.projectId) === requestedProjectId) : [];
  roundsLoaded.value = roundsResult.status === 'fulfilled' && !!roundsResult.value;
  rounds.value =
    roundsResult.status === 'fulfilled' && roundsResult.value ? roundsResult.value.filter((row) => String(row.projectId) === requestedProjectId) : [];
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
      projectId: props.projectId,
      roundId: round.roundId,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      statuses,
      ...(keyword.value ? { keyword: keyword.value } : {}),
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

// 只更新当前轮次计数和当前页。弹窗独立持有正在操作的任务，不重建轮次列表或抽屉。
function refreshVisibleRound() {
  if (
    disposed ||
    document.hidden ||
    route.path !== workspacePath ||
    workspaceTab.value !== 'tasks' ||
    panelVisible.value ||
    !isRunning.value ||
    !canTasks.value ||
    (!canDispatch.value && !canApprovePrice.value) ||
    loadingRound.value ||
    loadingTasks.value
  )
    return;
  void loadRoundMetadata(true);
  void loadTasks(true);
}

watch(
  () => selectedRound.value?.roundId,
  () => {
    taskFilter.value = 'all';
    keywordDraft.value = '';
    keyword.value = '';
    pageNum.value = 1;
    taskTotal.value = 0;
    taskAction.value = undefined;
  }
);
watch(selectedRound, () => loadRoundMetadata());
watch([selectedRound, taskFilter, keyword, pageNum, pageSize], () => loadTasks());
watch(workspaceTab, (tab, previous) => {
  if (tab === 'tasks' && previous !== 'tasks') void loadOverview();
});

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
  gap: var(--space-3);
  container-type: inline-size;
}
.project-header,
.project-title,
.project-summary,
.project-progress,
.project-tabs,
.panel-heading,
.round-list-actions,
.round-title,
.round-heading,
.round-actions,
.round-meta,
.task-filters,
.task-list-heading,
.task-search {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  min-width: 0;
}
.project-header {
  flex-shrink: 0;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: var(--space-3);
}
.project-title {
  flex-wrap: wrap;
}
.project-title h1 {
  color: var(--text-primary);
  font-size: var(--fs-page-title);
  line-height: var(--lh-page-title);
  overflow-wrap: anywhere;
  margin: 0;
  font-weight: 600;
}
.project-title > .el-button {
  flex: none;
  padding-inline: var(--space-2);
}
.project-summary {
  flex: 0 1 auto;
  justify-content: flex-end;
  flex-wrap: wrap;
  column-gap: var(--space-4);
  color: var(--text-muted);
  font-size: var(--fs-body);
}
.project-summary > span {
  white-space: nowrap;
}
.project-summary strong {
  color: var(--text-primary);
  font-size: var(--fs-section);
  font-weight: 600;
}
.project-progress {
  flex: 0 1 auto;
  white-space: nowrap;
  min-width: 0;
  max-width: 300px;
}
.project-progress .el-progress {
  flex: 1 1 144px;
  width: 144px;
  min-width: 0;
}
.project-progress :deep(.el-progress__text) {
  min-width: 0;
  color: var(--text-primary);
  font-size: var(--fs-section) !important;
  font-weight: 600;
}
.project-tabs {
  flex-shrink: 0;
  gap: var(--space-5);
  flex-wrap: wrap;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.project-tabs button {
  display: inline-flex;
  align-items: center;
  min-height: var(--control-height-lg, 40px);
  gap: var(--space-1);
  padding: 0 var(--space-1);
  border: 0;
  border-bottom: 2px solid transparent;
  background: transparent;
  color: var(--text-secondary);
  font: inherit;
  cursor: pointer;
}
.project-tabs button[aria-current='page'] {
  border-bottom-color: var(--color-primary);
  color: var(--color-primary);
  font-weight: 600;
}
.project-tabs button:hover {
  color: var(--color-primary);
}
.project-panels {
  display: grid;
  grid-template-columns: clamp(240px, 25%, 320px) minmax(0, 1fr);
  gap: var(--space-3);
  flex: 1;
  min-height: 380px;
}
.project-tab-content {
  min-width: 0;
  padding: 0;
}
.project-tab-content.surface-card {
  padding: var(--space-4);
}
.workspace-panel {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  padding: var(--space-4);
}
.panel-heading {
  justify-content: space-between;
  flex-wrap: wrap;
}
.workspace-panel h2 {
  margin: 0;
  font-size: var(--fs-section);
  line-height: var(--lh-section);
  font-weight: 600;
}
.muted {
  color: var(--text-muted);
  font-size: var(--fs-meta);
  line-height: var(--lh-meta);
}
.round-list-heading {
  padding-bottom: var(--space-2);
  border-bottom: 1px solid var(--el-border-color-lighter);
  margin-bottom: var(--space-2);
}
.round-list-actions {
  flex-wrap: wrap;
  gap: var(--space-1) var(--space-2);
}
.round-list-actions .el-button + .el-button,
.round-actions .el-button + .el-button,
.task-filters .el-button + .el-button,
.task-search .el-button + .el-button {
  margin-left: 0;
}
.panel-scroll {
  min-height: 0;
  overflow: auto;
  flex: 1;
}
.round-node {
  display: grid;
  gap: var(--space-1);
  width: 100%;
  margin-bottom: var(--space-2);
  padding: var(--space-3) var(--space-2);
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-primary);
  text-align: left;
  cursor: pointer;
  font: inherit;
}
.round-title {
  align-items: flex-start;
  justify-content: space-between;
}
.round-title strong {
  font-weight: 600;
  min-width: 0;
  overflow-wrap: anywhere;
}
.round-title .el-tag {
  flex: none;
}
.round-node-meta {
  overflow-wrap: anywhere;
}
.round-node:hover {
  background: var(--surface-container-low);
}
.round-node[aria-pressed='true'] {
  background: var(--color-primary-soft);
}
.round-node-progress {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
.round-node-progress .el-progress {
  flex: 1;
  min-width: 0;
}
.round-node-progress .muted {
  white-space: nowrap;
}
.round-heading,
.round-actions,
.round-meta,
.task-filters,
.task-list-heading,
.task-search {
  flex-wrap: wrap;
}
.round-heading h2 {
  min-width: 0;
  overflow-wrap: anywhere;
}
.round-actions {
  margin-inline-start: auto;
}
.round-meta {
  column-gap: var(--space-4);
  margin-top: var(--space-2);
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.round-meta > span {
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  min-width: 0;
  overflow-wrap: anywhere;
}
.task-filters {
  margin-top: var(--space-3);
}
.task-filters .el-button {
  padding-inline: var(--space-2);
}
.task-list-heading {
  justify-content: space-between;
  margin: var(--space-3) 0 var(--space-2);
}
.task-list-heading h3 {
  margin: 0;
  font-size: var(--fs-body);
  line-height: var(--lh-body);
  font-weight: 600;
}
.task-list-heading .muted {
  font-weight: 400;
  margin-inline-start: var(--space-1);
}
.task-search {
  flex: 0 1 auto;
  gap: var(--space-2);
}
.task-search .el-input {
  width: min(220px, 100%);
  flex: 1 1 160px;
  min-width: 0;
}
.task-search .el-button:last-child {
  padding-inline: var(--space-2);
}
.detail-scroll :deep(.el-table) {
  --el-table-header-bg-color: var(--surface-container-low);
}
.detail-scroll :deep(.el-table__cell) {
  padding-block: var(--space-1);
  min-height: var(--row-min-height);
}
.store-cell {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}
.store-cell strong {
  font-weight: 600;
  color: var(--text-primary);
  overflow-wrap: anywhere;
}
.store-cell .muted {
  overflow-wrap: anywhere;
}
.detail-empty {
  flex: 1;
}
.task-row-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-1) var(--space-2);
}
.task-row-actions .el-button + .el-button {
  margin-left: 0;
}
.project-pagination {
  display: flex;
  justify-content: safe flex-end;
  overflow: auto;
  padding-top: var(--space-2);
}
.project-pagination :deep(.pagination-container) {
  padding: 0 !important;
  margin: 0;
}
/* 在较窄的实际工作区内只减少轮次栏宽度，然后将两栏改为上下排列。 */
@container (max-width: 1020px) {
  .project-panels {
    grid-template-columns: minmax(200px, 24%) minmax(0, 1fr);
  }
  .workspace-panel {
    padding: var(--space-3);
  }
}
@container (max-width: 760px) {
  .project-summary {
    justify-content: flex-start;
  }
  .project-panels {
    grid-template-columns: minmax(0, 1fr);
    flex: none;
    min-height: 0;
  }
  .round-list-actions {
    margin-inline-start: auto;
  }
  .panel-scroll {
    flex: none;
    max-height: 55vh;
  }
  .workspace-panel:first-child .panel-scroll {
    max-height: 35vh;
  }
  .project-tabs {
    gap: var(--space-3);
  }
}
@container (max-width: 480px) {
  .round-actions {
    margin-inline-start: 0;
  }
  .task-search {
    width: 100%;
  }
  .project-progress {
    flex-basis: 100%;
    max-width: none;
  }
}
</style>
