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
              <el-form-item label="任务范围">
                <el-radio-group v-model="onlyUnassigned" @change="handleTaskQuery">
                  <el-radio-button :value="true">仅待分配</el-radio-button>
                  <el-radio-button :value="false">全部</el-radio-button>
                </el-radio-group>
              </el-form-item>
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
              <PageHeader title="单店任务" :total="taskTotal">
                <template v-if="canInviteVisitors" #actions>
                  <span class="batch-hint">可跨页选择待分配门店，向同一访问员发送邀请</span>
                  <span aria-live="polite">已选 {{ selectedTasks.length }} 家门店</span>
                  <el-button v-if="selectedTasks.length" link type="primary" @click="taskTable?.clearSelection()">清空选择</el-button>
                  <el-button type="primary" :disabled="!selectedTasks.length || taskLoading" @click="openBatch">批量派店</el-button>
                </template>
              </PageHeader>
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
                <el-table-column label="门店编码" align="center" prop="storeCode" width="140" show-overflow-tooltip />
                <el-table-column label="门店" align="center" prop="storeName" min-width="150" show-overflow-tooltip />
                <el-table-column label="城市" align="center" prop="city" width="100" />
                <el-table-column label="地址" align="center" prop="address" min-width="150" show-overflow-tooltip />
                <el-table-column label="单价" align="center" prop="finalPrice" width="100" />
                <el-table-column label="承接人" align="center" prop="visitorName" width="120">
                  <template #default="scope">{{ scope.row.visitorName || '-' }}</template>
                </el-table-column>
                <el-table-column label="状态" align="center" width="100">
                  <template #default="scope">
                    <el-tag :type="statusMeta(TASK_STATUS, scope.row.status).type">{{ statusMeta(TASK_STATUS, scope.row.status).label }}</el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="操作" align="center" width="110" fixed="right">
                  <template #default="scope">
                    <el-button v-hasPermi="['gs:dispatch:list']" link type="primary" @click="openDrawer(scope.row)">派店</el-button>
                  </template>
                </el-table-column>
              </el-table>
              <div class="table-pagination">
                <pagination v-show="taskTotal > 0" v-model:page="taskQuery.pageNum" v-model:limit="taskQuery.pageSize" :total="taskTotal" @pagination="getTasks" />
              </div>
            </template>
          </el-tab-pane>

          <el-tab-pane label="准入" name="admission">
            <el-empty v-if="!roundId" description="请先选择轮次" />
            <el-table v-else v-loading="admissionLoading" border :data="admissionList">
              <el-table-column label="访问员" align="center" prop="visitorName" show-overflow-tooltip />
              <el-table-column label="认证状态" align="center" width="110">
                <template #default="scope">
                  <el-tag :type="statusMeta(AUTH_STATUS, scope.row.authStatus).type">{{ statusMeta(AUTH_STATUS, scope.row.authStatus).label }}</el-tag>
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
                  <el-tag v-if="examMeta(scope.row.examStatus, scope.row.examAttempts)" :type="examMeta(scope.row.examStatus, scope.row.examAttempts)!.type">{{ examMeta(scope.row.examStatus, scope.row.examAttempts)!.label }}</el-tag>
                  <span v-else>—</span>
                </template>
              </el-table-column>
              <el-table-column label="通过时间" align="center" width="170">
                <template #default="scope">{{ scope.row.passedTime ? proxy?.parseTime(scope.row.passedTime) : '-' }}</template>
              </el-table-column>
              <el-table-column label="本轮任务数" align="center" prop="taskCount" width="110" />
              <el-table-column label="操作" align="center" width="120" fixed="right">
                <template #default="scope">
                  <el-button v-if="!scope.row.passed" v-hasPermi="['gs:dispatch:admission']" link type="primary" @click="handleAdmission(scope.row)">标记通过</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </SurfaceCard>
    </template>

    <el-drawer v-model="drawer.visible" :title="drawerTitle" size="75%" append-to-body :before-close="closeDrawer">
      <template v-if="drawer.batch">
        <el-alert type="info" :closable="false" show-icon title="每家门店分别发送邀请。访问员回应后仍需前台确认，同轮最多正式承接一家店。" />
        <div class="batch-stores">
          <el-tag v-for="task in selectedTasks" :key="task.taskId" type="info" :closable="!inviting && selectedTasks.length > 1" @close="removeTask(task)">
            {{ task.storeName }} · {{ task.storeCode }}
          </el-tag>
        </div>
        <el-alert v-if="batchFailures.length" type="warning" :closable="false" class="mb-2" :title="'待核对 ' + batchFailures.length + ' 家'">
          <div class="batch-errors">
            <div v-for="failure in batchFailures" :key="failure.taskId">{{ failure.label }}：{{ failure.message }}</div>
          </div>
        </el-alert>
      </template>
      <template v-if="showCandidates">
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
          <el-button
            v-hasPermi="['gs:dispatch:invite']"
            type="success"
            plain
            :disabled="!selectedIds.length || !canDispatch || candLoading"
            :loading="inviting"
            @click="handleInvite"
          >
            发送邀请{{ drawer.batch ? '（' + selectedTasks.length + ' 家）' : selectedIds.length ? '（' + selectedIds.length + '）' : '' }}
          </el-button>
        </el-form-item>
      </el-form>
      <el-table v-loading="candLoading" border :data="candList" row-key="visitorId" @selection-change="selectCandidates">
        <el-table-column v-if="drawer.batch" label="选择" width="60" align="center">
          <template #default="{ row }">
            <el-radio v-model="selectedIds[0]" :value="row.visitorId" :aria-label="row.nickName" :disabled="!canInvite(row) || inviting"><span /></el-radio>
          </template>
        </el-table-column>
        <el-table-column v-else-if="canDispatch && canInviteVisitors" type="selection" width="50" align="center" :selectable="canInvite" />
        <el-table-column label="昵称" align="center" prop="nickName" min-width="112" show-overflow-tooltip />
        <el-table-column label="手机" align="center" prop="mobile" width="130" />
        <el-table-column label="城市" align="center" prop="city" width="90" />
        <el-table-column label="认证" align="center" width="90">
          <template #default="scope">
            <el-tag :type="statusMeta(AUTH_STATUS, scope.row.authStatus).type">{{ statusMeta(AUTH_STATUS, scope.row.authStatus).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="完成数" align="center" prop="completedCount" width="80" />
        <el-table-column label="最近执行日" align="center" width="110">
          <template #default="scope">{{ scope.row.lastExecutedDate || '-' }}</template>
        </el-table-column>
        <el-table-column label="平均单价" align="center" width="90">
          <template #default="scope">{{ scope.row.avgPrice ?? '-' }}</template>
        </el-table-column>
        <el-table-column label="最近承接" align="center" width="160">
          <template #default="scope">{{ scope.row.lastAssignedTime ? proxy?.parseTime(scope.row.lastAssignedTime) : '-' }}</template>
        </el-table-column>
        <el-table-column v-if="!drawer.batch" label="去过本店" align="center" width="90">
          <template #default="scope">{{ scope.row.visitedThisStore ? '是' : '否' }}</template>
        </el-table-column>
        <el-table-column label="限制" align="center" min-width="160">
          <template #default="scope">
            <el-tag v-if="scope.row.repeatBlocked" type="danger">{{ scope.row.repeatReason || '触犯重复限制' }}</el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-pagination">
        <pagination v-show="candTotal > 0" v-model:page="candQuery.pageNum" v-model:limit="candQuery.pageSize" :total="candTotal" @pagination="getCandidates" />
      </div>
      </template>

      <div v-if="!drawer.batch" class="drawer-section mt-4">{{ selectionOnly ? '已接受邀请的访问员' : '邀请记录' }}</div>
      <el-table v-if="!drawer.batch" v-loading="invLoading" border :data="visibleInvitations" :empty-text="selectionOnly ? '暂无已接受的邀请' : '暂无邀请记录'">
        <el-table-column label="访问员" align="center" prop="visitorName" show-overflow-tooltip />
        <el-table-column label="状态" align="center" width="100">
          <template #default="scope">
            <el-tag :type="statusMeta(INVITATION_STATUS, scope.row.status).type">{{ statusMeta(INVITATION_STATUS, scope.row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="考试" align="center" min-width="150">
          <template #default="scope">
            <el-tag v-if="examMeta(scope.row.examStatus, scope.row.examAttempts)" :type="examMeta(scope.row.examStatus, scope.row.examAttempts)!.type">{{ examMeta(scope.row.examStatus, scope.row.examAttempts)!.label }}</el-tag>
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
            <el-button v-else-if="canSelectInvitation(scope.row.status)" v-hasPermi="['gs:dispatch:select']" link type="success" @click="handleSelect(scope.row)">确认承接人</el-button>
            <el-button v-if="canRevokeInvitation(scope.row.status)" v-hasPermi="['gs:dispatch:revoke']" link type="danger" @click="handleRevoke(scope.row)">撤销</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>
  </div>
</template>

<script setup name="GsDispatch" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import type { RoundVO } from '@/api/gs/round/types';
import type { TaskVO } from '@/api/gs/task/types';
import { batchInvite, inviteVisitors, listAdmissions, listCandidates, listDispatchRoundOptions, listDispatchTasks, listInvitations, markAdmission, revokeInvitation, selectInvitation } from '@/api/gs/dispatch';
import type { AdmissionVO, CandidateQuery, CandidateVO, InvitationVO } from '@/api/gs/dispatch/types';
import { checkPermi } from '@/utils/permission';
import { ask } from '../common/confirm';
import { BRAND_TENANT_TIP_ROUND, isDefaultTenant } from '../common/tenant';
import { useRemoteOptions } from '../common/remoteOptions';
import { TASK_STATUS } from '../task/status';
import { AUTH_STATUS, INVITATION_STATUS, admissionMeta, admissionSourceLabel, authStatusOptions, canInvite, canRevokeInvitation, canSelectInvitation, examMeta, statusMeta } from './status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const defaultTenant = computed(() => isDefaultTenant());

const props = defineProps<{ round?: RoundVO; initialTask?: TaskVO; mode?: 'invite' | 'select' | 'history' }>();
const emit = defineEmits<{ changed: [] }>();
const activeTab = ref('dispatch');
const roundId = ref(props.round?.roundId);

// ---- 轮次远程搜索（只列执行中）
const { options: rounds, loading: roundLoading, search: searchRounds } = useRemoteOptions(listDispatchRoundOptions, (r) => r.roundId, roundId);

// ---- 任务列表
const onlyUnassigned = ref(true);
const storeFilters = reactive({ city: '', keyword: '' });
const appliedFilters = ref<{ city?: string; keyword?: string }>({});
const taskEmptyText = computed(() => {
  if (appliedFilters.value.city || appliedFilters.value.keyword) return '未找到符合条件的门店';
  if (props.round && onlyUnassigned.value) return '本轮暂无待分配任务，可切换到「全部」查看已派门店';
});
const taskTable = ref<ElTableInstance>();
const selectedTasks = ref<TaskVO[]>([]);
const isUnassigned = (task: TaskVO) => task.status === 'unassigned';
const removeTask = (task: TaskVO) => {
  taskTable.value?.toggleRowSelection(task, false);
  batchFailures.value = batchFailures.value.filter((failure) => failure.taskId !== task.taskId);
};
const taskList = ref<TaskVO[]>([]);
const taskTotal = ref(0);
const taskLoading = ref(false);
const taskQuery = ref<PageQuery>({ pageNum: 1, pageSize: 10 });
let taskRequest = 0;
const getTasks = async () => {
  if (defaultTenant.value || !roundId.value || props.initialTask) return;
  const request = ++taskRequest;
  taskLoading.value = true;
  try {
    const res = await listDispatchTasks({ ...taskQuery.value, ...appliedFilters.value, roundId: roundId.value, onlyUnassigned: onlyUnassigned.value });
    if (request !== taskRequest) return;
    res.rows.filter((row) => !isUnassigned(row)).forEach(removeTask);
    taskList.value = res.rows;
    taskTotal.value = res.total;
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
  onlyUnassigned.value = true;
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
  if (!(await ask(proxy?.$modal.confirm('这是线下培训考试通过后的手工标记，标记后该访问员本轮待准入的任务将按规则推进。确认标记"' + row.visitorName + '"准入通过吗？')))) return;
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
  taskTable.value?.clearSelection();
  selectedTasks.value = [];
  drawer.visible = false;
  drawer.task = undefined;
  taskList.value = [];
  taskTotal.value = 0;
  taskLoading.value = false;
  admissionList.value = [];
  admissionLoading.value = false;
  taskQuery.value.pageNum = 1;
  refreshTab();
};
watch(() => props.round?.roundId, (id) => {
  roundId.value = id;
  handleRoundChange();
});

// ---- 抽屉：候选人与邀请
const drawer = reactive<{ visible: boolean; task?: TaskVO; batch: boolean }>({ visible: false, batch: false });
const canDispatch = computed(() => drawer.task?.status === 'unassigned');
const canInviteVisitors = computed(() => checkPermi(['gs:dispatch:invite']));
const selectionOnly = computed(() => props.mode === 'select');
const showCandidates = computed(() => !props.initialTask || (
  props.mode === 'invite' && props.round?.status === 'running' && canDispatch.value && canInviteVisitors.value
));
const drawerTitle = computed(() => {
  if (drawer.batch) return '批量派店 · 已选 ' + selectedTasks.value.length + ' 家门店';
  const title = selectionOnly.value ? '确认承接人：' : showCandidates.value ? '派店：' : '邀请记录：';
  return title + (drawer.task?.storeName ?? '');
});
const candQuery = ref<Partial<CandidateQuery>>({ pageNum: 1, pageSize: 10, city: '', keyword: '', authStatus: '' });
const candList = ref<CandidateVO[]>([]);
const candTotal = ref(0);
const candLoading = ref(false);
const selectedIds = ref<Array<number | string>>([]);
const selectCandidates = (rows: CandidateVO[]) => {
  if (!drawer.batch) selectedIds.value = rows.map((row) => row.visitorId);
};
const batchFailures = ref<Array<{ taskId: TaskVO['taskId']; label: string; message: string }>>([]);
const inviting = ref(false);
const closeDrawer = (done: () => void) => {
  if (!inviting.value) done();
};
const invList = ref<InvitationVO[]>([]);
const visibleInvitations = computed(() => selectionOnly.value ? invList.value.filter((row) => row.status === 'accepted') : invList.value);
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
    if (drawer.task?.taskId === id) invList.value = res.data ?? [];
  } finally {
    if (drawer.task?.taskId === id) invLoading.value = false;
  }
};
const openDrawer = (task: TaskVO, batch = false) => {
  drawer.batch = batch;
  batchFailures.value = [];
  drawer.task = task;
  drawer.visible = true;
  candQuery.value = { pageNum: 1, pageSize: 10, city: '', keyword: '', authStatus: '' };
  candList.value = [];
  candTotal.value = 0;
  invList.value = [];
  selectedIds.value = [];
  if (showCandidates.value) getCandidates();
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
  if (round !== roundId.value) return;
  batchFailures.value = [];
  let sent = 0;
  // 接口按每批最多 100 家处理，成功的门店立即移出选择，避免重试时重复发送。
  const batchSize = 100;
  for (let start = 0; start < tasks.length; start += batchSize) {
    const group = tasks.slice(start, start + batchSize);
    const response = await batchInvite({ roundId: round, taskIds: group.map((task) => task.taskId), visitorId: visitor.visitorId })
      .catch(() => undefined);
    if (roundId.value !== round) return;
    const results = new Map(response?.data?.map((result) => [String(result.taskId), result]));
    for (const task of group) {
      const result = results.get(String(task.taskId));
      if (result?.success) {
        sent++;
        removeTask(task);
      } else {
        batchFailures.value.push({ taskId: task.taskId, label: `${task.storeName} · ${task.storeCode}`, message: result?.message || '未确认发送结果，请核对邀请记录' });
      }
    }
    if (!response) break;
  }
  if (sent) {
    emit('changed');
    proxy?.$modal.msgSuccess(`已向${visitor.nickName}发送 ${sent} 家门店的邀请`);
  }
  if (!batchFailures.value.length) drawer.visible = false;
};

const handleInvite = async () => {
  if (!canInviteVisitors.value || !canDispatch.value || !drawer.task || !selectedIds.value.length || inviting.value) return;
  inviting.value = true;
  try {
    if (drawer.batch) return await sendBatch();
    const res = await inviteVisitors({ taskId: drawer.task.taskId, visitorIds: selectedIds.value });
    const results = res.data ?? [];
    if (results.some((item) => item.success)) emit('changed');
    const nameOf = (id: number | string) => candList.value.find((c) => String(c.visitorId) === String(id))?.nickName ?? String(id);
    results.forEach((r) => {
      const text = nameOf(r.visitorId) + (r.success ? '：邀请已发送' : '：' + (r.message || '邀请失败'));
      if (r.success) proxy?.$modal.msgSuccess(text);
      else proxy?.$modal.msgError(text);
    });
  } finally {
    inviting.value = false;
  }
  getCandidates();
  getInvitations();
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

.batch-stores {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}
.batch-hint {
  align-self: center;
  color: var(--text-muted);
  font-size: 13px;
}
.batch-stores,
.batch-errors {
  max-height: 120px;
  overflow: auto;
  margin-top: 12px;
}
.blocked-reason {
  color: var(--el-color-warning-dark-2);
  margin-right: 8px;
}
.drawer-section {
  margin-bottom: 8px;
  font-weight: 600;
}
</style>
