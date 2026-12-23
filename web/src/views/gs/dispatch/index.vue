<template>
  <div :class="{ 'app-container p-2': !round }">
    <PageHeader v-if="!round" title="派店" subtitle="给待分配的单店任务邀请访问员、确认承接人，并维护本轮准入记录" />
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

      <SurfaceCard tier="lowest" class="table-card">
        <el-tabs v-model="activeTab" @tab-change="handleTabChange">
          <el-tab-pane label="派店" name="dispatch">
            <el-form :inline="true" class="mb-2">
              <el-form-item label="任务范围">
                <el-radio-group v-model="onlyUnassigned" @change="handleTaskQuery">
                  <el-radio-button :value="true">仅待分配</el-radio-button>
                  <el-radio-button :value="false">全部</el-radio-button>
                </el-radio-group>
              </el-form-item>
            </el-form>
            <el-empty v-if="!roundId" description="请先选择轮次" />
            <template v-else>
              <el-table
                v-loading="taskLoading"
                border
                :data="taskList"
                :empty-text="round && onlyUnassigned ? '本轮暂无待分配任务，可切换到「全部」查看已派门店' : undefined"
              >
                <el-table-column label="门店编码" align="center" prop="storeCode" width="140" show-overflow-tooltip />
                <el-table-column label="门店" align="center" prop="storeName" show-overflow-tooltip />
                <el-table-column label="城市" align="center" prop="city" width="100" />
                <el-table-column label="地址" align="center" prop="address" show-overflow-tooltip />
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

    <el-drawer v-model="drawer.visible" :title="drawerTitle + (drawer.task?.storeName ?? '')" size="75%" append-to-body>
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
            :disabled="!selectedIds.length || !canDispatch"
            :loading="inviting"
            @click="handleInvite"
          >
            发送邀请{{ selectedIds.length ? '（' + selectedIds.length + '）' : '' }}
          </el-button>
        </el-form-item>
      </el-form>
      <el-table v-loading="candLoading" border :data="candList" row-key="visitorId" @selection-change="(rows: CandidateVO[]) => (selectedIds = rows.map((r) => r.visitorId))">
        <el-table-column v-if="canDispatch && canInviteVisitors" type="selection" width="50" align="center" :selectable="canInvite" />
        <el-table-column label="昵称" align="center" prop="nickName" show-overflow-tooltip />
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
        <el-table-column label="去过本店" align="center" width="90">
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

      <div class="drawer-section mt-4">{{ selectionOnly ? '已接受邀请的访问员' : '邀请记录' }}</div>
      <el-table v-loading="invLoading" border :data="visibleInvitations" :empty-text="selectionOnly ? '暂无已接受的邀请' : '暂无邀请记录'">
        <el-table-column label="访问员" align="center" prop="visitorName" show-overflow-tooltip />
        <el-table-column label="状态" align="center" width="100">
          <template #default="scope">
            <el-tag :type="statusMeta(INVITATION_STATUS, scope.row.status).type">{{ statusMeta(INVITATION_STATUS, scope.row.status).label }}</el-tag>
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
import { inviteVisitors, listAdmissions, listCandidates, listDispatchRoundOptions, listDispatchTasks, listInvitations, markAdmission, revokeInvitation, selectInvitation } from '@/api/gs/dispatch';
import { AdmissionVO, CandidateQuery, CandidateVO, InvitationVO } from '@/api/gs/dispatch/types';
import { checkPermi } from '@/utils/permission';
import { ask } from '../common/confirm';
import { BRAND_TENANT_TIP_ROUND, isDefaultTenant } from '../common/tenant';
import { useRemoteOptions } from '../common/remoteOptions';
import { TASK_STATUS } from '../task/status';
import { AUTH_STATUS, INVITATION_STATUS, admissionMeta, authStatusOptions, canInvite, canRevokeInvitation, canSelectInvitation, statusMeta } from './status';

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
const taskList = ref<TaskVO[]>([]);
const taskTotal = ref(0);
const taskLoading = ref(false);
const taskQuery = ref<PageQuery>({ pageNum: 1, pageSize: 10 });
const getTasks = async () => {
  if (defaultTenant.value || !roundId.value || props.initialTask) return;
  const selectedRound = roundId.value;
  taskLoading.value = true;
  try {
    const res = await listDispatchTasks({ ...taskQuery.value, roundId: selectedRound, onlyUnassigned: onlyUnassigned.value });
    if (roundId.value !== selectedRound) return;
    taskList.value = res.rows;
    taskTotal.value = res.total;
  } finally {
    if (roundId.value === selectedRound) taskLoading.value = false;
  }
};
const handleTaskQuery = () => {
  taskQuery.value.pageNum = 1;
  getTasks();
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

// ---- 抽屉：候选人与邀请
const drawer = reactive<{ visible: boolean; task?: TaskVO }>({ visible: false });
const canDispatch = computed(() => drawer.task?.status === 'unassigned');
const canInviteVisitors = computed(() => checkPermi(['gs:dispatch:invite']));
const selectionOnly = computed(() => props.mode === 'select');
const showCandidates = computed(() => !props.initialTask || (
  props.mode === 'invite' && props.round?.status === 'running' && canDispatch.value && canInviteVisitors.value
));
const drawerTitle = computed(() => selectionOnly.value ? '确认承接人：' : showCandidates.value ? '派店：' : '邀请记录：');
const candQuery = ref<Partial<CandidateQuery>>({ pageNum: 1, pageSize: 10, city: '', keyword: '', authStatus: '' });
const candList = ref<CandidateVO[]>([]);
const candTotal = ref(0);
const candLoading = ref(false);
const selectedIds = ref<Array<number | string>>([]);
const inviting = ref(false);
const invList = ref<InvitationVO[]>([]);
const visibleInvitations = computed(() => selectionOnly.value ? invList.value.filter((row) => row.status === 'accepted') : invList.value);
const invLoading = ref(false);

const getCandidates = async () => {
  if (!drawer.task) return;
  const id = drawer.task.taskId;
  candLoading.value = true;
  try {
    const res = await listCandidates({ ...candQuery.value, taskId: id });
    if (drawer.task?.taskId !== id) return;
    candList.value = res.rows;
    candTotal.value = res.total;
  } finally {
    if (drawer.task?.taskId === id) candLoading.value = false;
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
const openDrawer = (task: TaskVO) => {
  drawer.task = task;
  drawer.visible = true;
  candQuery.value = { pageNum: 1, pageSize: 10, city: '', keyword: '', authStatus: '' };
  candList.value = [];
  candTotal.value = 0;
  invList.value = [];
  selectedIds.value = [];
  if (showCandidates.value) getCandidates();
  getInvitations();
};

const handleInvite = async () => {
  if (!drawer.task || !selectedIds.value.length) return;
  inviting.value = true;
  try {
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
.blocked-reason {
  color: var(--el-color-warning-dark-2);
  margin-right: 8px;
}
.drawer-section {
  margin-bottom: 8px;
  font-weight: 600;
}
</style>
