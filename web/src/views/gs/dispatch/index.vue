<template>
  <div :class="{ 'list-page': !round }">
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_ROUND" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else-if="!initialTask">
      <SurfaceCard v-if="!round" tier="lowest" class="filter-card">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="轮次">
            <el-select
              v-model="roundId"
              placeholder="选择执行中的轮次（输入名称搜索）"
              filterable
              clearable
              remote
              reserve-keyword
              :remote-method="searchRounds"
              :loading="roundLoading"
              style="width: 320px"
              @change="handleRoundChange"
            >
              <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
            </el-select>
          </el-form-item>
        </el-form>
      </SurfaceCard>

      <SurfaceCard tier="lowest" :class="round ? 'dispatch-card' : 'table-card'">
        <el-tabs v-model="activeTab" @tab-change="handleTabChange">
          <el-tab-pane label="派店" name="dispatch">
            <el-form :inline="true" class="task-filters" @submit.prevent="handleTaskQuery">
              <el-form-item label="城市">
                <el-input v-model="storeFilters.city" placeholder="门店城市" clearable style="width: 140px" @clear="handleTaskQuery" />
              </el-form-item>
              <el-form-item label="门店">
                <el-input v-model="storeFilters.keyword" placeholder="门店名称或编码" clearable style="width: 180px" @clear="handleTaskQuery" />
              </el-form-item>
              <el-form-item>
                <el-button type="primary" icon="Search" native-type="submit">搜索</el-button>
                <el-button icon="Refresh" @click="resetTaskQuery">重置</el-button>
              </el-form-item>
            </el-form>
            <el-empty v-if="!roundId" description="请先选择轮次" />
            <template v-else>
              <div class="dispatch-stages">
                <button
                  v-for="stage in stages"
                  :key="stage.value"
                  type="button"
                  class="stage-card"
                  :class="{ active: taskStage === stage.value }"
                  :aria-pressed="taskStage === stage.value"
                  @click="changeStage(stage.value)"
                >
                  <span>{{ stage.label }}</span
                  ><strong>{{ stageCounts[stage.value] ?? 0 }}</strong>
                </button>
              </div>
              <PageHeader title="单店任务" :total="taskTotal" unit="家">
                <template #actions>
                  <el-button :type="taskStage === 'all' ? 'primary' : 'default'" plain @click="changeStage('all')">全部</el-button
                  ><el-button icon="Refresh" @click="getTasks">刷新</el-button>
                  <span v-if="canInviteVisitors" aria-live="polite"
                    >已选 {{ selectedTasks.length }} 家 · 本页 {{ selectedOnPage }} 家 · 其他页 {{ selectedTasks.length - selectedOnPage }} 家</span
                  >
                  <el-button v-if="selectedTasks.length" link type="primary" @click="taskTable?.clearSelection()">清空选择</el-button>
                  <el-button v-if="canInviteVisitors" type="primary" :disabled="!selectedTasks.length || taskLoading" @click="openBatch"
                    >批量派店</el-button
                  >
                </template>
              </PageHeader>
              <div v-if="canInviteVisitors && selectedTasks.length" class="selected-stores">
                <el-tag v-for="task in selectedTasks" :key="task.taskId" closable type="info" @close="removeTask(task)"
                  >{{ task.storeName }} · {{ task.storeCode }}</el-tag
                >
              </div>
              <el-table
                ref="taskTable"
                class="dispatch-tasks"
                row-key="taskId"
                v-loading="taskLoading"
                border
                :data="taskList"
                :empty-text="taskEmptyText"
                @selection-change="(rows: TaskVO[]) => (selectedTasks = rows)"
              >
                <el-table-column v-if="canInviteVisitors" type="selection" width="48" align="center" reserve-selection :selectable="isUnassigned" />
                <el-table-column label="门店" min-width="150" show-overflow-tooltip>
                  <template #default="{ row }"
                    ><div>{{ row.storeName }}</div>
                    <div class="meta">{{ row.storeCode }}</div></template
                  >
                </el-table-column>
                <el-table-column label="城市 / 地址" min-width="160" show-overflow-tooltip>
                  <template #default="{ row }"
                    ><div>{{ row.city }}</div>
                    <div class="meta">{{ row.address }}</div></template
                  >
                </el-table-column>
                <el-table-column label="单价" align="right" prop="finalPrice" width="90" />
                <el-table-column label="待回复" align="right" width="80"
                  ><template #default="{ row }">{{ row.pendingInviteCount ?? 0 }}</template></el-table-column
                >
                <el-table-column label="已接受" align="right" width="80"
                  ><template #default="{ row }">{{ row.acceptedInviteCount ?? 0 }}</template></el-table-column
                >
                <el-table-column label="承接人" align="center" prop="visitorName" width="120">
                  <template #default="scope">{{ scope.row.visitorName || '-' }}</template>
                </el-table-column>
                <el-table-column label="进度" align="center" width="125">
                  <template #default="scope">
                    <el-tag :type="stageMeta(scope.row).type">{{ stageMeta(scope.row).label }}</el-tag>
                    <div v-if="dispatchGroup(scope.row) === 'assigned'" class="meta">{{ statusMeta(TASK_STATUS, scope.row.status).label }}</div>
                  </template>
                </el-table-column>
                <el-table-column label="操作" align="center" min-width="175" fixed="right">
                  <template #default="scope">
                    <el-button
                      v-if="dispatchGroup(scope.row) === 'awaiting_selection' && canSelectVisitors"
                      link
                      type="primary"
                      @click="openDrawer(scope.row, false, 'records')"
                      >确认承接人</el-button
                    >
                    <el-button
                      v-if="isUnassigned(scope.row) && canInviteVisitors"
                      link
                      type="primary"
                      @click="openDrawer(scope.row, false, 'candidates')"
                      >{{ dispatchGroup(scope.row) === 'unassigned' ? '发送邀请' : '继续邀请' }}</el-button
                    >
                    <el-button v-hasPermi="['gs:dispatch:list']" link type="primary" @click="openDrawer(scope.row, false, 'records')"
                      >邀请记录</el-button
                    >
                  </template>
                </el-table-column>
              </el-table>
              <div class="table-pagination">
                <pagination
                  v-show="taskTotal > 0"
                  v-model:page="taskQuery.pageNum"
                  v-model:limit="taskQuery.pageSize"
                  :total="taskTotal"
                  @pagination="getTasks"
                />
              </div>
            </template>
          </el-tab-pane>

          <el-tab-pane label="准入" name="admission">
            <el-empty v-if="!roundId" description="请先选择轮次" />
            <el-table v-else v-loading="admissionLoading" border :data="admissionList">
              <el-table-column label="访问员" align="center" prop="visitorName" show-overflow-tooltip />
              <el-table-column label="认证状态" align="center" width="110">
                <template #default="scope">
                  <el-tag :type="statusMeta(AUTH_STATUS, scope.row.authStatus).type">{{
                    statusMeta(AUTH_STATUS, scope.row.authStatus).label
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="准入状态" align="center" width="110">
                <template #default="scope">
                  <el-tag :type="admissionMeta(scope.row.passed).type">{{ admissionMeta(scope.row.passed).label }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="来源" align="center" width="100">
                <template #default="scope">
                  <el-tag v-if="scope.row.passed && scope.row.source" type="info" effect="plain">{{ admissionSourceLabel(scope.row.source) }}</el-tag>
                  <span v-else>-</span>
                </template>
              </el-table-column>
              <el-table-column label="考试" align="center" min-width="150">
                <template #default="scope">
                  <el-tag
                    v-if="examMeta(scope.row.examStatus, scope.row.examAttempts)"
                    :type="examMeta(scope.row.examStatus, scope.row.examAttempts)!.type"
                    >{{ examMeta(scope.row.examStatus, scope.row.examAttempts)!.label }}</el-tag
                  >
                  <span v-else>—</span>
                </template>
              </el-table-column>
              <el-table-column label="通过时间" align="center" width="170">
                <template #default="scope">{{ scope.row.passedTime ? proxy?.parseTime(scope.row.passedTime) : '-' }}</template>
              </el-table-column>
              <el-table-column label="本轮任务数" align="center" prop="taskCount" width="110" />
              <el-table-column label="操作" align="center" width="120" fixed="right">
                <template #default="scope">
                  <el-button v-if="!scope.row.passed" v-hasPermi="['gs:dispatch:admission']" link type="primary" @click="handleAdmission(scope.row)"
                    >标记通过</el-button
                  >
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </SurfaceCard>
    </template>

    <el-drawer v-model="drawer.visible" :title="drawerTitle" size="min(100%, 1100px)" append-to-body :before-close="closeDrawer">
      <div v-if="!drawer.batch && drawer.task" class="drawer-context">
        <strong>{{ drawer.task.roundName || round?.roundName }}</strong>
        <span>{{ drawer.task.storeName }} · {{ drawer.task.storeCode }}</span>
        <span>{{ drawer.task.city }} {{ drawer.task.address }}</span>
        <span>最终单价 {{ drawer.task.finalPrice ?? '—' }}</span>
        <el-tag>{{ stageMeta(drawer.task).label }}</el-tag>
      </div>
      <template v-if="drawer.batch">
        <el-alert type="info" :closable="false" show-icon title="每家门店分别发送邀请。访问员回应后仍需前台确认，同轮最多正式承接一家店。" />
        <div class="selection-summary">
          已选 {{ selectedTasks.length }} 家 · 本页 {{ selectedOnPage }} 家 · 其他页 {{ selectedTasks.length - selectedOnPage }} 家
        </div>
        <div class="batch-stores">
          <el-tag v-for="task in selectedTasks" :key="task.taskId" type="info" :closable="!inviting" @close="removeTask(task)">
            {{ task.storeName }} · {{ task.storeCode }}
          </el-tag>
        </div>
        <el-alert
          v-if="batchFailures.length || batchSent || batchVerified"
          :type="batchFailures.length ? 'warning' : 'success'"
          :closable="false"
          class="mb-2"
          :title="
            '已发送 ' +
            batchSent +
            ' 家 · 已核对有效邀请 ' +
            batchVerified +
            ' 家 · 失败 ' +
            batchFailures.filter((item) => !item.unknown && !item.message.startsWith('未发送')).length +
            ' 家 · 待核对 ' +
            batchFailures.filter((item) => item.unknown).length +
            ' 家 · 未发送 ' +
            batchFailures.filter((item) => item.message.startsWith('未发送')).length +
            ' 家'
          "
        >
          <div class="batch-errors">
            <p v-if="hasUnknown" class="meta">邀请记录用于核对业务结果，邮件记录用于核对通知。</p>
            <div v-for="failure in batchFailures" :key="failure.taskId">
              {{ failure.label }}：{{ failure.message }}
              <el-button v-if="failure.unknown" link type="primary" :disabled="inviting" @click="verifyBatch(failure)">核对邀请记录</el-button>
            </div>
          </div>
        </el-alert>
      </template>
      <el-alert v-if="!drawer.batch && singleResults.length" type="info" :closable="false" title="邀请结果"
        ><div v-for="result in singleResults" :key="result.visitorId">{{ result.label }}：{{ result.message }}</div></el-alert
      >
      <div v-if="!drawer.batch && showCandidates" class="drawer-tabs">
        <el-radio-group v-model="drawerTab" @change="loadTabCandidates">
          <el-radio-button value="candidates">候选访问员</el-radio-button>
          <el-radio-button value="records">邀请记录</el-radio-button>
        </el-radio-group>
      </div>
      <div v-if="showCandidates" v-show="drawer.batch || drawerTab === 'candidates'">
        <div class="drawer-section">候选访问员</div>
        <el-form :inline="true" :model="candQuery" @submit.prevent>
          <el-form-item label="城市">
            <el-input v-model="candQuery.city" placeholder="城市" clearable style="width: 140px" @keyup.enter="handleCandQuery" />
          </el-form-item>
          <el-form-item label="关键字">
            <el-input v-model="candQuery.keyword" placeholder="昵称或手机号" clearable style="width: 180px" @keyup.enter="handleCandQuery" />
          </el-form-item>
          <el-form-item label="认证状态">
            <el-select v-model="candQuery.authStatus" placeholder="全部" clearable style="width: 130px">
              <el-option v-for="opt in authStatusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="Search" @click="handleCandQuery">搜索</el-button>
          </el-form-item>
        </el-form>
        <el-table ref="candidateTable" v-loading="candLoading" border :data="candList" row-key="visitorId" @selection-change="selectCandidates">
          <el-table-column v-if="drawer.batch" label="选择" width="60" align="center">
            <template #default="{ row }">
              <el-radio v-model="selectedIds[0]" :value="row.visitorId" :aria-label="row.nickName" :disabled="!canInvite(row) || inviting"
                ><span
              /></el-radio>
            </template>
          </el-table-column>
          <el-table-column v-else-if="canDispatch && canInviteVisitors" type="selection" width="50" align="center" :selectable="canInvite" />
          <el-table-column label="访问员" min-width="145">
            <template #default="{ row }"
              ><div>{{ row.nickName }}</div>
              <div class="meta">{{ row.mobile }}</div></template
            >
          </el-table-column>
          <el-table-column label="城市 / 认证" min-width="110">
            <template #default="{ row }">
              <div>{{ row.city || '—' }}</div>
              <el-tag :type="statusMeta(AUTH_STATUS, row.authStatus).type">{{ statusMeta(AUTH_STATUS, row.authStatus).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="历史完成 / 均价" min-width="120" align="right">
            <template #default="{ row }"
              ><div>{{ row.completedCount }} 次</div>
              <div class="meta">均价 {{ row.avgPrice ?? '—' }}</div></template
            >
          </el-table-column>
          <el-table-column label="最近执行 / 承接" min-width="165">
            <template #default="{ row }"
              ><div>{{ row.lastExecutedDate || '—' }}</div>
              <div class="meta">{{ row.lastAssignedTime ? proxy?.parseTime(row.lastAssignedTime) : '—' }}</div></template
            >
          </el-table-column>
          <el-table-column v-if="!drawer.batch" label="去过本店" align="center" width="90">
            <template #default="{ row }">{{ row.visitedThisStore ? '是' : '否' }}</template>
          </el-table-column>
          <el-table-column label="限制" align="center" min-width="160">
            <template #default="scope">
              <el-tag v-if="scope.row.repeatBlocked" type="danger">{{ scope.row.repeatReason || '触犯重复限制' }}</el-tag>
              <span v-else>-</span>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-pagination">
          <pagination
            v-show="candTotal > 0"
            v-model:page="candQuery.pageNum"
            v-model:limit="candQuery.pageSize"
            :total="candTotal"
            @pagination="getCandidates"
          />
        </div>
      </div>

      <div v-if="!drawer.batch && (!showCandidates || drawerTab === 'records')" class="drawer-section mt-4">
        {{ selectionOnly ? '已接受邀请的访问员' : '邀请记录' }}
        <el-button v-if="mode === 'select'" link type="primary" @click="selectionOnly = !selectionOnly">
          {{ selectionOnly ? '全部邀请记录' : '仅看已接受' }}
        </el-button>
        <el-button link type="primary" icon="Refresh" :loading="invLoading" @click="getInvitations">刷新记录</el-button>
      </div>
      <el-table
        v-if="!drawer.batch && (!showCandidates || drawerTab === 'records')"
        v-loading="invLoading"
        border
        :data="visibleInvitations"
        :empty-text="selectionOnly ? '暂无已接受的邀请' : '暂无邀请记录'"
      >
        <el-table-column label="访问员" align="center" prop="visitorName" show-overflow-tooltip />
        <el-table-column label="进度" align="center" width="125">
          <template #default="scope">
            <el-tag :type="statusMeta(INVITATION_STATUS, scope.row.status).type">{{ statusMeta(INVITATION_STATUS, scope.row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="考试" align="center" min-width="150">
          <template #default="scope">
            <el-tag
              v-if="examMeta(scope.row.examStatus, scope.row.examAttempts)"
              :type="examMeta(scope.row.examStatus, scope.row.examAttempts)!.type"
              >{{ examMeta(scope.row.examStatus, scope.row.examAttempts)!.label }}</el-tag
            >
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="发出时间" align="center" width="160">
          <template #default="scope">{{ scope.row.sentTime ? proxy?.parseTime(scope.row.sentTime) : '-' }}</template>
        </el-table-column>
        <el-table-column label="过期时间" align="center" width="160">
          <template #default="scope">{{ scope.row.expireTime ? proxy?.parseTime(scope.row.expireTime) : '-' }}</template>
        </el-table-column>
        <el-table-column label="响应时间" align="center" width="160">
          <template #default="scope">{{ scope.row.respondTime ? proxy?.parseTime(scope.row.respondTime) : '-' }}</template>
        </el-table-column>
        <el-table-column v-if="!initialTask || round?.status === 'running'" label="操作" align="center" width="220">
          <template #default="scope">
            <span v-if="scope.row.blockedReason" class="blocked-reason">{{ scope.row.blockedReason }}</span>
            <el-button
              v-else-if="canSelectInvitation(scope.row.status)"
              v-hasPermi="['gs:dispatch:select']"
              link
              type="success"
              @click="handleSelect(scope.row)"
              >确认承接人</el-button
            >
            <el-button
              v-if="canRevokeInvitation(scope.row.status)"
              v-hasPermi="['gs:dispatch:revoke']"
              link
              type="danger"
              @click="handleRevoke(scope.row)"
              >撤销</el-button
            >
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <div class="drawer-footer">
          <span v-if="showCandidates && (drawer.batch || drawerTab === 'candidates')"
            >已选 {{ selectedIds.length }} 位访问员<span v-if="drawer.batch"> · {{ selectedTasks.length }} 家门店</span></span
          >
          <el-button :disabled="inviting" @click="drawer.visible = false">关闭</el-button>
          <el-button
            v-if="showCandidates && (drawer.batch || drawerTab === 'candidates')"
            v-hasPermi="['gs:dispatch:invite']"
            type="primary"
            :disabled="!selectedIds.length || !canDispatch || candLoading || hasUnknown || (drawer.batch && !selectedTasks.length)"
            :loading="inviting"
            @click="handleInvite"
          >
            发送邀请{{ drawer.batch ? '（' + selectedTasks.length + ' 家）' : selectedIds.length ? '（' + selectedIds.length + '）' : '' }}
          </el-button>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup name="GsDispatch" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import type { RoundVO } from '@/api/gs/round/types';
import type { TaskVO } from '@/api/gs/task/types';
import {
  batchInvite,
  inviteVisitors,
  listAdmissions,
  listCandidates,
  listDispatchRoundOptions,
  listDispatchTasks,
  listInvitations,
  markAdmission,
  revokeInvitation,
  selectInvitation
} from '@/api/gs/dispatch';
import type { AdmissionVO, CandidateQuery, CandidateVO, InvitationVO } from '@/api/gs/dispatch/types';
import { checkPermi } from '@/utils/permission';
import { ask } from '../common/confirm';
import { BRAND_TENANT_TIP_ROUND, isDefaultTenant } from '../common/tenant';
import { useRemoteOptions } from '../common/remoteOptions';
import { TASK_STATUS } from '../task/status';
import {
  AUTH_STATUS,
  INVITATION_STATUS,
  admissionMeta,
  admissionSourceLabel,
  authStatusOptions,
  canInvite,
  canRevokeInvitation,
  canSelectInvitation,
  examMeta,
  statusMeta
} from './status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const defaultTenant = computed(() => isDefaultTenant());

const props = defineProps<{ round?: RoundVO; initialTask?: TaskVO; mode?: 'invite' | 'select' | 'history' }>();
const emit = defineEmits<{ changed: [] }>();
const activeTab = ref('dispatch');
const roundId = ref(props.round?.roundId);

// ---- 轮次远程搜索（只列执行中）
const { options: rounds, loading: roundLoading, search: searchRounds } = useRemoteOptions(listDispatchRoundOptions, (r) => r.roundId, roundId);

// ---- 任务列表
const stages = [
  { value: 'unassigned', label: '待分配' },
  { value: 'awaiting_reply', label: '待访问员回复' },
  { value: 'awaiting_selection', label: '待前台确认' },
  { value: 'assigned', label: '已分配' }
];
const taskStage = ref('all');
const stageCounts = ref<Record<string, number>>({});
const dispatchGroup = (row: TaskVO) => {
  if (row.status === 'cancelled') return 'cancelled';
  if (row.status !== 'unassigned') return 'assigned';
  return row.dispatchStage ?? 'unassigned';
};
const stageMeta = (row: TaskVO) => {
  const group = dispatchGroup(row);
  const stage = stages.find((item) => item.value === group);
  return stage
    ? {
        label: stage.label,
        type: group === 'assigned' ? ('success' as const) : group === 'awaiting_selection' ? ('warning' as const) : ('info' as const)
      }
    : statusMeta(TASK_STATUS, row.status);
};
const changeStage = (stage: string) => {
  taskStage.value = stage;
  taskQuery.value.pageNum = 1;
  getTasks();
};
const storeFilters = reactive({ city: '', keyword: '' });
const appliedFilters = ref<{ city?: string; keyword?: string }>({});
const taskEmptyText = computed(() => {
  if (appliedFilters.value.city || appliedFilters.value.keyword) return '未找到符合条件的门店';
  if (taskStage.value !== 'all') return '当前阶段没有门店，可切换到「全部」查看';
});
const taskTable = ref<ElTableInstance>();
const selectedTasks = ref<TaskVO[]>([]);
const isUnassigned = (task: TaskVO) => task.status === 'unassigned';
const removeTask = (task: TaskVO) => {
  taskTable.value?.toggleRowSelection(task, false);
  batchFailures.value = batchFailures.value.filter((failure) => failure.taskId !== task.taskId || failure.unknown);
};
const taskList = ref<TaskVO[]>([]);
const selectedOnPage = computed(() => selectedTasks.value.filter((task) => taskList.value.some((row) => row.taskId === task.taskId)).length);
const taskTotal = ref(0);
const taskLoading = ref(false);
const taskQuery = ref<PageQuery>({ pageNum: 1, pageSize: 10 });
let taskRequest = 0;
const getTasks = async () => {
  if (defaultTenant.value || !roundId.value || props.initialTask) return;
  const request = ++taskRequest;
  taskLoading.value = true;
  try {
    const res = await listDispatchTasks({ ...taskQuery.value, ...appliedFilters.value, roundId: roundId.value, stage: taskStage.value });
    if (request !== taskRequest) return;
    res.rows.filter((row) => !isUnassigned(row)).forEach(removeTask);
    taskList.value = res.rows;
    taskTotal.value = res.total;
    stageCounts.value = res.stageCounts ?? {};
  } finally {
    if (request === taskRequest) taskLoading.value = false;
  }
};
const handleTaskQuery = () => {
  const city = storeFilters.city.trim();
  const keyword = storeFilters.keyword.trim();
  appliedFilters.value = { ...(city && { city }), ...(keyword && { keyword }) };
  taskQuery.value.pageNum = 1;
  getTasks();
};
const resetTaskQuery = () => {
  storeFilters.city = '';
  storeFilters.keyword = '';
  taskStage.value = 'all';
  handleTaskQuery();
};

// ---- 准入
const admissionList = ref<AdmissionVO[]>([]);
const admissionLoading = ref(false);
const getAdmissions = async () => {
  if (defaultTenant.value || !roundId.value) return;
  const selectedRound = roundId.value;
  admissionLoading.value = true;
  try {
    const res = await listAdmissions(selectedRound);
    if (roundId.value === selectedRound) admissionList.value = res.data ?? [];
  } finally {
    if (roundId.value === selectedRound) admissionLoading.value = false;
  }
};
const handleAdmission = async (row: AdmissionVO) => {
  if (
    !(await ask(
      proxy?.$modal.confirm(
        '这是线下培训考试通过后的手工标记，标记后该访问员本轮待准入的任务将按规则推进。确认标记"' + row.visitorName + '"准入通过吗？'
      )
    ))
  )
    return;
  await markAdmission({ roundId: roundId.value!, visitorId: row.visitorId });
  proxy?.$modal.msgSuccess('已标记通过');
  emit('changed');
  getAdmissions();
  getTasks();
};

const refreshTab = () => (activeTab.value === 'admission' ? getAdmissions() : getTasks());
const handleTabChange = () => refreshTab();
const handleRoundChange = () => {
  taskRequest++;
  candidateRequest++;
  batchFailures.value = [];
  batchSent.value = 0;
  batchVerified.value = 0;
  singleByTask.value = {};
  taskTable.value?.clearSelection();
  selectedTasks.value = [];
  drawer.visible = false;
  drawer.task = undefined;
  taskList.value = [];
  taskTotal.value = 0;
  stageCounts.value = {};
  taskStage.value = 'all';
  taskLoading.value = false;
  admissionList.value = [];
  admissionLoading.value = false;
  taskQuery.value.pageNum = 1;
  refreshTab();
};
watch(
  () => props.round?.roundId,
  (id) => {
    roundId.value = id;
    handleRoundChange();
  }
);

// ---- 抽屉：候选人与邀请
const drawer = reactive<{ visible: boolean; task?: TaskVO; batch: boolean }>({ visible: false, batch: false });
const canDispatch = computed(() => drawer.task?.status === 'unassigned');
const drawerTab = ref<'candidates' | 'records'>('candidates');
const canSelectVisitors = computed(() => checkPermi(['gs:dispatch:select']));
const canInviteVisitors = computed(() => checkPermi(['gs:dispatch:invite']));
const selectionOnly = ref(props.mode === 'select');
const showCandidates = computed(
  () => !props.initialTask || (props.round?.status === 'running' && canDispatch.value && canInviteVisitors.value)
);
const drawerTitle = computed(() => {
  if (drawer.batch) return '批量派店 · 已选 ' + selectedTasks.value.length + ' 家门店';
  const title = drawerTab.value === 'candidates' ? '派店：' : selectionOnly.value ? '确认承接人：' : '邀请记录：';
  return title + (drawer.task?.storeName ?? '');
});
const candQuery = ref<Partial<CandidateQuery>>({ pageNum: 1, pageSize: 10, city: '', keyword: '', authStatus: '' });
const candList = ref<CandidateVO[]>([]);
const candTotal = ref(0);
const candLoading = ref(false);
const candidateTable = ref<ElTableInstance>();
const selectedIds = ref<Array<number | string>>([]);
const selectCandidates = (rows: CandidateVO[]) => {
  if (!drawer.batch) selectedIds.value = rows.map((row) => row.visitorId);
};
type BatchFailure = { taskId: TaskVO['taskId']; label: string; message: string; unknown?: boolean; visitorId?: CandidateVO['visitorId'] };
const batchFailures = ref<BatchFailure[]>([]);
const batchSent = ref(0);
const batchVerified = ref(0);
type SingleResult = { visitorId: CandidateVO['visitorId']; label: string; message: string; unknown?: boolean };
const singleByTask = ref<Record<string, SingleResult[]>>({});
const singleResults = computed(() => singleByTask.value[String(drawer.task?.taskId)] ?? []);
const unknownSingle = computed(() => singleResults.value.some((result) => result.unknown));
const inviting = ref(false);
const hasUnknown = computed(() => (drawer.batch ? batchFailures.value.some((failure) => failure.unknown) : unknownSingle.value));
const closeDrawer = (done: () => void) => {
  if (!inviting.value) done();
};
const invList = ref<InvitationVO[]>([]);
const visibleInvitations = computed(() =>
  [...(selectionOnly.value ? invList.value.filter((row) => row.status === 'accepted') : invList.value)].sort(
    (a, b) => Number(b.status === 'accepted' && !b.blockedReason) - Number(a.status === 'accepted' && !a.blockedReason)
  )
);
const invLoading = ref(false);

let candidateRequest = 0;
const getCandidates = async () => {
  if (!drawer.task) return;
  const request = ++candidateRequest;
  const id = drawer.task.taskId;
  if (drawer.batch) selectedIds.value = [];
  candLoading.value = true;
  try {
    const res = await listCandidates({ ...candQuery.value, taskId: id });
    if (request !== candidateRequest) return;
    candList.value = res.rows;
    candTotal.value = res.total;
  } finally {
    if (request === candidateRequest) candLoading.value = false;
  }
};
const handleCandQuery = () => {
  candQuery.value.pageNum = 1;
  getCandidates();
};
const getInvitations = async () => {
  if (!drawer.task) return;
  const id = drawer.task.taskId;
  invLoading.value = true;
  try {
    const res = await listInvitations(id);
    if (drawer.task?.taskId === id) {
      invList.value = res.data ?? [];
      if (unknownSingle.value) {
        for (const result of singleResults.value.filter((item) => item.unknown)) {
          const record = invList.value.find((row) => String(row.visitorId) === String(result.visitorId));
          const active = record && ['sent', 'accepted', 'selected'].includes(record.status);
          result.message = active
            ? '已核对存在有效邀请：' + statusMeta(INVITATION_STATUS, record.status).label
            : record
              ? '已查到历史邀请：' + statusMeta(INVITATION_STATUS, record.status).label + '，可重新发送'
              : '未查到邀请记录，可重试';
          result.unknown = false;
          if (active) {
            const candidate = candList.value.find((item) => String(item.visitorId) === String(result.visitorId));
            if (candidate) candidateTable.value?.toggleRowSelection(candidate, false);
            selectedIds.value = selectedIds.value.filter((id) => String(id) !== String(result.visitorId));
          }
        }
      }
    }
  } finally {
    if (drawer.task?.taskId === id) invLoading.value = false;
  }
};
// 项目内从确认或历史进入时，首次切到候选页才查询，返回时保留已选访问员。
const loadTabCandidates = () => {
  if (drawerTab.value === 'candidates' && !candLoading.value && !candList.value.length) void getCandidates();
};
const openDrawer = (task: TaskVO, batch = false, tab: 'candidates' | 'records' = props.mode === 'invite' ? 'candidates' : 'records') => {
  candidateRequest++;
  drawerTab.value = batch ? 'candidates' : tab;
  drawer.batch = batch;

  drawer.task = task;
  drawer.visible = true;
  candQuery.value = { pageNum: 1, pageSize: 10, city: '', keyword: '', authStatus: '' };
  candList.value = [];
  candTotal.value = 0;
  invList.value = [];
  selectedIds.value = [];
  candLoading.value = false;
  if (showCandidates.value && (!props.initialTask || drawerTab.value === 'candidates')) getCandidates();
  if (!batch) getInvitations();
};

const openBatch = () => {
  if (!canInviteVisitors.value || !selectedTasks.value.length || taskLoading.value) return;
  // 候选资格按轮次判断。借用同轮首个任务查询，批量时不展示单店到访信息。
  openDrawer(selectedTasks.value[0], true);
};

const sendBatch = async () => {
  const visitor = candList.value.find((row) => row.visitorId === selectedIds.value[0]);
  const tasks = selectedTasks.value.slice();
  const round = roundId.value;
  if (!visitor || !canInvite(visitor) || !round || !tasks.length) return;
  const recipient = visitor.nickName + (visitor.mobile ? `（${visitor.mobile}）` : '');
  if (!(await ask(proxy?.$modal.confirm(`确认向「${recipient}」发送 ${tasks.length} 家门店的邀请吗？同轮最多正式承接一家。`)))) return;
  if (round !== roundId.value || hasUnknown.value) return;
  batchFailures.value = [];
  batchSent.value = 0;
  batchVerified.value = 0;
  let sent = 0;
  // 接口按每批最多 100 家处理，成功的门店立即移出选择，避免重试时重复发送。
  const batchSize = 100;
  for (let start = 0; start < tasks.length; start += batchSize) {
    const group = tasks.slice(start, start + batchSize);
    const response = await batchInvite({ roundId: round, taskIds: group.map((task) => task.taskId), visitorId: visitor.visitorId }).catch(
      () => undefined
    );
    if (roundId.value !== round) return;
    const results = new Map(response?.data?.map((result) => [String(result.taskId), result]));
    for (const task of group) {
      const result = results.get(String(task.taskId));
      if (result?.success) {
        sent++;
        batchSent.value++;
        removeTask(task);
      } else {
        batchFailures.value.push({
          taskId: task.taskId,
          label: `${task.storeName} · ${task.storeCode}`,
          message: result?.message || (result ? '邀请失败' : '未确认发送结果，请核对邀请记录'),
          unknown: !result,
          visitorId: visitor.visitorId
        });
      }
    }
    if (!response?.data) {
      for (const task of tasks.slice(start + group.length)) {
        batchFailures.value.push({ taskId: task.taskId, label: task.storeName + ' · ' + task.storeCode, message: '未发送（前一批结果未知）' });
      }
      break;
    }
  }
  if (sent) {
    emit('changed');
    proxy?.$modal.msgSuccess(`已向${visitor.nickName}发送 ${sent} 家门店的邀请`);
  }
  getTasks();
};

const verifyBatch = async (failure: BatchFailure) => {
  if (!failure.unknown || inviting.value) return;
  inviting.value = true;
  try {
    const response = await listInvitations(failure.taskId);
    const record = response.data?.find((row) => String(row.visitorId) === String(failure.visitorId));
    if (record && ['sent', 'accepted', 'selected'].includes(record.status)) {
      failure.unknown = false;
      const task = selectedTasks.value.find((row) => row.taskId === failure.taskId);
      if (task) removeTask(task);
      else batchFailures.value = batchFailures.value.filter((item) => item !== failure);
      batchVerified.value++;
      emit('changed');
      getTasks();
      proxy?.$modal.msgSuccess('已查到该访问员的邀请记录：' + statusMeta(INVITATION_STATUS, record.status).label);
    } else {
      failure.unknown = false;
      failure.message = record
        ? '已查到历史邀请：' + statusMeta(INVITATION_STATUS, record.status).label + '，可重新发送'
        : '未查到该访问员的邀请记录，可重试';
    }
  } finally {
    inviting.value = false;
  }
};

const handleInvite = async () => {
  if (!canInviteVisitors.value || !canDispatch.value || !drawer.task || !selectedIds.value.length || inviting.value || hasUnknown.value) return;
  inviting.value = true;
  try {
    if (drawer.batch) return await sendBatch();
    const ids = [...selectedIds.value];
    const taskId = drawer.task.taskId;
    const activeRound = roundId.value;
    const res = await inviteVisitors({ taskId, visitorIds: ids }).catch(() => undefined);
    if (roundId.value !== activeRound || drawer.task?.taskId !== taskId) return;
    const results = res?.data ?? [];
    singleByTask.value[String(taskId)] = ids.map((visitorId) => {
      const result = results.find((item) => String(item.visitorId) === String(visitorId));
      return {
        visitorId,
        label: candList.value.find((c) => String(c.visitorId) === String(visitorId))?.nickName ?? String(visitorId),
        message: result?.success ? '已发送' : result?.message || (result ? '邀请失败' : '未确认发送结果，请核对邀请记录'),
        unknown: !result
      };
    });
    if (unknownSingle.value) drawerTab.value = 'records';
    if (results.some((item) => item.success)) emit('changed');
    const sentIds = new Set(results.filter((item) => item.success).map((item) => String(item.visitorId)));
    candList.value.filter((item) => sentIds.has(String(item.visitorId))).forEach((item) => candidateTable.value?.toggleRowSelection(item, false));
    selectedIds.value = selectedIds.value.filter((id) => !sentIds.has(String(id)));
  } finally {
    inviting.value = false;
  }
  // 重新装入表格会清空 Element Plus 的当前勾选。只有全部发送成功才刷新候选。
  if (!selectedIds.value.length) getCandidates();
  getInvitations();
  getTasks();
};

const handleSelect = async (row: InvitationVO) => {
  if (row.blockedReason || !canSelectInvitation(row.status)) return;
  if (!(await ask(proxy?.$modal.confirm('确认"' + row.visitorName + '"为承接人吗？该任务其他有效邀请将变为未选中并通知对方。')))) return;
  await selectInvitation(row.invitationId);
  proxy?.$modal.msgSuccess('已确认承接人');
  if (drawer.task) removeTask(drawer.task);
  drawer.visible = false;
  emit('changed');
  getTasks();
};
const handleRevoke = async (row: InvitationVO) => {
  if (!(await ask(proxy?.$modal.confirm('确认撤销给"' + row.visitorName + '"的邀请吗？')))) return;
  await revokeInvitation(row.invitationId);
  proxy?.$modal.msgSuccess('已撤销');
  emit('changed');
  getInvitations();
  getTasks();
};

onMounted(() => {
  if (defaultTenant.value) return;
  if (props.initialTask) {
    if (String(props.initialTask.roundId) === String(props.round?.roundId)) openDrawer(props.initialTask);
  } else if (props.round) getTasks();
  else searchRounds();
});
</script>

<style scoped>
.dispatch-card {
  padding: var(--space-4);
}
.task-filters :deep(.el-form-item) {
  margin: 0 var(--space-4) var(--space-3) 0;
}

.batch-stores,
.selected-stores {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
  margin-bottom: var(--space-3);
}
.batch-hint {
  align-self: center;
  color: var(--text-muted);
  font-size: var(--fs-meta);
}
.batch-stores,
.batch-errors {
  max-height: 120px;
  overflow: auto;
  margin-top: var(--space-3);
}
.blocked-reason {
  color: var(--el-color-warning-dark-2);
  margin-right: var(--space-2);
}
.drawer-section {
  margin-bottom: var(--space-2);
  font-weight: 600;
}
.dispatch-stages {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(120px, 1fr));
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}
.stage-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  text-align: left;
  padding: var(--space-3);
  border: 1px solid var(--el-border-color);
  border-radius: var(--radius-sm);
  background: var(--surface-container-lowest);
  color: var(--text-primary);
  cursor: pointer;
}
.stage-card.active {
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
  color: var(--color-primary);
}
.stage-card strong {
  font-size: var(--fs-page-title);
}
.meta {
  color: var(--text-muted);
  font-size: var(--fs-meta);
}
.drawer-context,
.drawer-footer,
.drawer-tabs {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  flex-wrap: wrap;
  margin-bottom: var(--space-3);
}
.drawer-context {
  position: sticky;
  top: 0;
  z-index: 2;
  background: var(--surface-container-lowest);
  padding: var(--space-3) 0;
}
.drawer-footer {
  justify-content: flex-end;
}
</style>
