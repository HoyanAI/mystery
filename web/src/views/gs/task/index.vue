<template>
  <div :class="{ 'app-container p-2': !round }">
    <PageHeader v-if="!round" title="单店任务" subtitle="查看各轮次生成的单店任务，调价、审批价格、取消与撤回" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_ROUND" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else-if="!initialDetail">
      <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
        <SurfaceCard v-show="showSearch" tier="lowest" class="filter-card">
          <el-form ref="queryFormRef" :model="queryParams" :inline="true">
            <el-form-item v-if="!round" label="轮次" prop="roundId">
              <el-select
                v-model="queryParams.roundId"
                placeholder="全部轮次（输入名称搜索）"
                clearable
                filterable
                remote
                reserve-keyword
                :remote-method="searchRounds"
                :loading="roundLoading"
                style="width: 240px"
              >
                <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
              </el-select>
            </el-form-item>
            <el-form-item label="状态" prop="status">
              <el-select v-model="queryParams.status" placeholder="任务状态" clearable style="width: 140px">
                <el-option v-for="opt in taskStatusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
              </el-select>
            </el-form-item>
            <el-form-item label="城市" prop="city">
              <el-input v-model="queryParams.city" placeholder="请输入城市" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="大区" prop="region">
              <el-input v-model="queryParams.region" placeholder="请输入大区" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="门店编码" prop="storeCode">
              <el-input v-model="queryParams.storeCode" placeholder="请输入门店编码" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
              <el-button icon="Refresh" @click="resetQuery">重置</el-button>
            </el-form-item>
          </el-form>
        </SurfaceCard>
      </transition>

      <SurfaceCard tier="lowest" no-pad class="table-card">
        <div class="table-actions">
          <el-row class="mb8 list-toolbar list-toolbar--filter">
            <el-button
              v-if="canApprovePrice"
              :type="pendingOnly ? 'primary' : pendingCount ? 'warning' : 'default'"
              :aria-pressed="pendingOnly"
              plain
              @click="togglePending"
            >
              待调价审批 {{ pendingCount ?? '—' }}
            </el-button>
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </el-row>
        </div>
        <el-table v-loading="loading" border :data="taskList" :empty-text="pendingOnly ? '暂无符合条件的待审批调价申请' : undefined">
          <el-table-column v-if="!round" label="轮次" align="center" prop="roundName" show-overflow-tooltip />
          <el-table-column label="门店编码" align="center" prop="storeCode" width="130" />
          <el-table-column label="门店名称" :min-width="round ? 150 : undefined" align="center" prop="storeName" show-overflow-tooltip />
          <el-table-column label="城市" align="center" prop="city" width="90" />
          <el-table-column label="大区" align="center" prop="region" width="90" />
          <el-table-column label="基准价" align="right" prop="basePrice" width="90" />
          <el-table-column label="最终单价" align="right" prop="finalPrice" width="100" />
          <el-table-column label="承接人" align="center" prop="visitorName" :width="round ? 138 : 100" :show-overflow-tooltip="!!round" />
          <el-table-column label="状态" align="center" width="90">
            <template #default="scope">
              <el-tag :type="statusMeta(TASK_STATUS, scope.row.status).type">{{ statusMeta(TASK_STATUS, scope.row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" align="center" width="170">
            <template #default="scope">{{ proxy?.parseTime(scope.row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="260" align="center" class-name="small-padding fixed-width" fixed="right">
            <template #default="scope">
              <el-button v-hasPermi="['gs:task:query']" link type="primary" @click="handleDetail(scope.row)">详情</el-button>
              <el-button v-if="canCancel(scope.row.status)" v-hasPermi="['gs:task:price']" link type="primary" @click="handlePrice(scope.row)">调价</el-button>
              <el-button v-if="canWithdraw(scope.row.status)" v-hasPermi="['gs:task:withdraw']" link type="warning" @click="openReason('withdraw', scope.row)">撤回</el-button>
              <el-button v-if="canCancel(scope.row.status)" v-hasPermi="['gs:task:cancel']" link type="danger" @click="openReason('cancel', scope.row)">取消</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="table-pagination">
          <pagination
            v-show="total > 0"
            v-model:page="queryParams.pageNum"
            v-model:limit="queryParams.pageSize"
            :total="total"
            @pagination="getList"
          />
        </div>
      </SurfaceCard>
    </template>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detail.visible" title="任务详情" size="min(900px, 100vw)" append-to-body>
      <div v-loading="detail.loading">
        <template v-if="detail.data">
          <el-descriptions title="门店快照" :column="2" border>
            <el-descriptions-item label="轮次">{{ detail.data.roundName }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="statusMeta(TASK_STATUS, detail.data.status).type">{{ statusMeta(TASK_STATUS, detail.data.status).label }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="门店编码">{{ detail.data.storeCode }}</el-descriptions-item>
            <el-descriptions-item label="门店名称">{{ detail.data.storeName }}</el-descriptions-item>
            <el-descriptions-item label="省市">{{ detail.data.province }} {{ detail.data.city }}</el-descriptions-item>
            <el-descriptions-item label="大区 / 小区">{{ detail.data.region }} / {{ detail.data.subRegion }}</el-descriptions-item>
            <el-descriptions-item label="地址" :span="2">{{ detail.data.address }}</el-descriptions-item>
            <el-descriptions-item label="承接人">{{ detail.data.visitorName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="当前步骤">{{ detail.data.currentStep || '-' }}</el-descriptions-item>
            <el-descriptions-item v-if="detail.data.cancelReason" label="取消原因" :span="2">{{ detail.data.cancelReason }}</el-descriptions-item>
          </el-descriptions>
          <el-button v-if="canViewDraft" class="mt-4" plain type="primary" @click="openDraft">查看草稿</el-button>
          <el-button v-if="canQueryReview" class="mt-4" plain @click="openSubmissionHistory">查看提交历史</el-button>
          <el-descriptions title="价格" :column="2" border class="mt-4">
            <el-descriptions-item label="基准价">{{ detail.data.basePrice }}</el-descriptions-item>
            <el-descriptions-item label="最终单价">{{ detail.data.finalPrice }}</el-descriptions-item>
          </el-descriptions>

          <div class="section-title">调价记录</div>
          <el-table border :data="detail.data.priceAdjusts" empty-text="暂无调价记录">
            <el-table-column label="原价" prop="oldPrice" width="80" align="right" />
            <el-table-column label="新价" prop="newPrice" width="80" align="right" />
            <el-table-column label="上调比例" width="90" align="right">
              <template #default="scope">{{ scope.row.ratio === null || scope.row.ratio === undefined || scope.row.ratio === '' ? '—' : scope.row.ratio + '%' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90" align="center">
              <template #default="scope">
                <el-tag :type="statusMeta(PRICE_ADJUST_STATUS, scope.row.status).type">{{ statusMeta(PRICE_ADJUST_STATUS, scope.row.status).label }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="申请" min-width="150" show-overflow-tooltip>
              <template #default="scope">{{ scope.row.applicantName }}：{{ scope.row.reason }}</template>
            </el-table-column>
            <el-table-column label="审批" min-width="130" show-overflow-tooltip>
              <template #default="scope">
                <span v-if="scope.row.approverName">{{ scope.row.approverName }}：{{ scope.row.approveRemark || '-' }}</span>
                <span v-else>-</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="130" align="center" fixed="right">
              <template #default="scope">
                <template v-if="scope.row.status === 'pending'">
                  <el-button v-hasPermi="['gs:task:priceApprove']" link type="success" @click="handleApprove(scope.row, true)">通过</el-button>
                  <el-button v-hasPermi="['gs:task:priceApprove']" link type="danger" @click="handleApprove(scope.row, false)">驳回</el-button>
                </template>
              </template>
            </el-table-column>
          </el-table>

          <div class="section-title">审计日志</div>
          <el-table border :data="detail.data.auditLogs" empty-text="暂无日志">
            <el-table-column label="时间" width="160">
              <template #default="scope">{{ proxy?.parseTime(scope.row.operTime) }}</template>
            </el-table-column>
            <el-table-column label="操作人" prop="operatorName" width="90" />
            <el-table-column label="动作" prop="action" width="120" show-overflow-tooltip />
            <el-table-column label="原因" prop="reason" show-overflow-tooltip />
            <el-table-column label="变更" min-width="180">
              <template #default="scope">
                <div v-for="(line, i) in formatChanges(scope.row.beforeValue, scope.row.afterValue)" :key="i">{{ line }}</div>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </el-drawer>

    <el-drawer v-model="draft.visible" title="查看草稿" size="720px" append-to-body>
      <ReviewDetail v-if="draft.visible && canViewDraft && draft.taskId != null" :key="draft.taskId" :task-id="draft.taskId" draft />
    </el-drawer>
    <el-drawer v-model="history.visible" title="查看提交历史" size="720px" append-to-body>
      <ReviewSubmissionHistory v-if="history.visible && canQueryReview && history.taskId != null" :key="history.taskId" :task-id="history.taskId" />
    </el-drawer>

    <!-- 调价 -->
    <el-dialog v-model="priceDialog.visible" title="调整单价" width="480px" append-to-body>
      <el-form ref="priceFormRef" :model="priceForm" :rules="priceRules" label-width="90px">
        <el-form-item label="门店">{{ priceDialog.row?.storeCode }} {{ priceDialog.row?.storeName }}</el-form-item>
        <el-form-item label="基准价">{{ priceDialog.row?.basePrice }}</el-form-item>
        <el-form-item label="当前单价">{{ priceDialog.row?.finalPrice }}</el-form-item>
        <el-form-item label="新单价" prop="newPrice">
          <el-input-number v-model="priceForm.newPrice" :min="0" :precision="2" :controls="false" style="width: 180px" />
          <span class="ratio-text" :class="{ up: ratio > 0 }">相对基准价 {{ ratio > 0 ? '+' : '' }}{{ ratio }}%</span>
        </el-form-item>
        <el-form-item label="调价原因" prop="reason">
          <el-input v-model="priceForm.reason" type="textarea" maxlength="200" show-word-limit placeholder="请输入调价原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="priceDialog.visible = false">取 消</el-button>
          <el-button type="primary" :loading="priceDialog.submitting" @click="submitPrice">确 定</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 取消、撤回 -->
    <el-dialog v-model="reasonDialog.visible" :title="reasonDialog.type === 'cancel' ? '取消任务' : '撤回任务'" width="460px" append-to-body>
      <el-alert
        :title="reasonDialog.type === 'cancel' ? '取消后任务终止，不可恢复' : '撤回后任务回到待分配，承接人清空，原访问员的草稿保留'"
        type="warning"
        show-icon
        :closable="false"
        class="mb-2"
      />
      <el-form ref="reasonFormRef" :model="reasonDialog" :rules="reasonRules">
        <el-form-item label="原因" prop="reason" label-width="60px">
          <el-input v-model="reasonDialog.reason" type="textarea" maxlength="200" show-word-limit placeholder="请输入原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="reasonDialog.visible = false">取 消</el-button>
          <el-button type="primary" :loading="reasonDialog.submitting" @click="submitReason">确 定</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsTask" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import { onActivated } from 'vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { listTask, getPendingPriceCount, getTask, adjustTaskPrice, approvePrice, rejectPrice, cancelTask, withdrawTask } from '@/api/gs/task';
import { PriceAdjustVO, PriceForm, TaskDetail, TaskQuery, TaskVO } from '@/api/gs/task/types';
import { listRound } from '@/api/gs/round';
import { RoundVO } from '@/api/gs/round/types';
import auth from '@/plugins/auth';
import { BRAND_TENANT_TIP_ROUND, isDefaultTenant } from '../common/tenant';
import ReviewDetail from '../review/components/ReviewDetail.vue';
import ReviewSubmissionHistory from '../review/components/ReviewSubmissionHistory.vue';
import { formatChanges } from './auditFormat';
import { reasonRule } from '../visitor/status';
import { PRICE_ADJUST_STATUS, TASK_STATUS, canCancel, canWithdraw, priceRatio, statusMeta, taskStatusOptions } from './status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const props = defineProps<{ round?: RoundVO; initialDetail?: TaskVO }>();
const emit = defineEmits<{ changed: [] }>();
const defaultTenant = computed(() => isDefaultTenant());
const canApprovePrice = computed(() => auth.hasPermiAnd(['gs:task:list', 'gs:task:priceApprove']));
const pendingOnly = ref(false);
const pendingCount = ref<number>();

const taskList = ref<TaskVO[]>([]);
const loading = ref(false);
const showSearch = ref(true);
const total = ref(0);
const queryFormRef = ref<ElFormInstance>();
const priceFormRef = ref<ElFormInstance>();
const reasonFormRef = ref<ElFormInstance>();

const queryParams = ref<TaskQuery>({ pageNum: 1, pageSize: 10, roundId: undefined, status: '', city: '', region: '', storeCode: '' });

// ---- 轮次远程搜索
const rounds = ref<RoundVO[]>([]);
const roundLoading = ref(false);
const searchRounds = async (keyword = '') => {
  if (defaultTenant.value) return;
  roundLoading.value = true;
  try {
    const res = await listRound({ pageNum: 1, pageSize: 30, roundName: keyword });
    const kept = rounds.value.filter((r) => String(r.roundId) === String(queryParams.value.roundId) && !res.rows.some((x) => x.roundId === r.roundId));
    rounds.value = [...kept, ...res.rows];
  } finally {
    roundLoading.value = false;
  }
};

let listRequest = 0;
const getList = async (): Promise<void> => {
  if (defaultTenant.value || props.initialDetail) return;
  const request = ++listRequest;
  const params = { ...queryParams.value };
  if (props.round) params.roundId = props.round.roundId;
  if (canApprovePrice.value && pendingOnly.value) params.pendingPriceApproval = true;
  loading.value = true;
  pendingCount.value = undefined;
  if (canApprovePrice.value && !params.pendingPriceApproval) {
    getPendingPriceCount(params).then(({ data }) => {
      if (request === listRequest) pendingCount.value = Number(data);
    }).catch(() => { /* 请求层提示错误，保留筛选入口和未知数量。 */ });
  }
  try {
    const res = await listTask(params);
    if (request !== listRequest) return;
    if (params.pendingPriceApproval) {
      pendingCount.value = Number(res.total);
      const lastPage = Math.max(1, Math.ceil(res.total / params.pageSize));
      if (params.pageNum > lastPage) {
        queryParams.value.pageNum = lastPage;
        return getList();
      }
    }
    taskList.value = res.rows;
    total.value = res.total;
  } catch (error) {
    if (request === listRequest) {
      taskList.value = [];
      total.value = 0;
    }
    throw error;
  } finally {
    if (request === listRequest) loading.value = false;
  }
};

const handleQuery = () => {
  queryParams.value.pageNum = 1;
  getList();
};

const togglePending = () => {
  pendingOnly.value = !pendingOnly.value;
  handleQuery();
};

const resetQuery = () => {
  queryFormRef.value?.resetFields();
  queryParams.value.roundId = undefined;
  pendingOnly.value = false;
  handleQuery();
};

// ---- 详情
const detail = reactive({ visible: false, loading: false, data: undefined as TaskDetail | undefined });
const draft = reactive({ visible: false, taskId: undefined as TaskVO['taskId'] | undefined });
const history = reactive({ visible: false, taskId: undefined as TaskVO['taskId'] | undefined });
const canQueryReview = computed(() => auth.hasPermiAnd(['gs:task:query', 'gs:review:query']));
const canViewDraft = computed(() => {
  const row = detail.data;
  return (
    !!row &&
    ['unassigned', 'gated', 'ready', 'doing', 'returned'].includes(row.status) &&
    canQueryReview.value
  );
});

const openDraft = () => {
  if (!canViewDraft.value || !detail.data) return;
  draft.taskId = detail.data.taskId;
  draft.visible = true;
};

const openSubmissionHistory = () => {
  if (!canQueryReview.value || !detail.data) return;
  history.taskId = detail.data.taskId;
  history.visible = true;
};

const loadDetail = async (taskId: number | string) => {
  detail.loading = true;
  try {
    const res = await getTask(taskId);
    detail.data = res.data;
  } finally {
    detail.loading = false;
  }
};

const handleDetail = async (row: TaskVO) => {
  detail.data = undefined;
  detail.visible = true;
  await loadDetail(row.taskId);
};

// ---- 调价
const priceDialog = reactive({ visible: false, submitting: false, row: undefined as TaskVO | undefined });
const priceForm = reactive<PriceForm>({ newPrice: undefined as unknown as number, reason: '' });
const priceRules = {
  newPrice: [{ required: true, message: '请输入新单价', trigger: 'blur' }],
  reason: [reasonRule('请输入调价原因')]
};
const ratio = computed(() => priceRatio(Number(priceDialog.row?.basePrice), Number(priceForm.newPrice)));

const handlePrice = (row: TaskVO) => {
  priceDialog.row = row;
  priceForm.newPrice = undefined as unknown as number;
  priceForm.reason = '';
  priceDialog.visible = true;
  priceFormRef.value?.clearValidate();
};

const submitPrice = () => {
  priceFormRef.value?.validate(async (valid: boolean) => {
    if (!valid || !priceDialog.row) return;
    priceDialog.submitting = true;
    try {
      const res = await adjustTaskPrice(priceDialog.row.taskId, { newPrice: priceForm.newPrice, reason: priceForm.reason.trim() });
      if (res.data?.applied === false) proxy?.$modal.msgSuccess('已提交审批');
      else proxy?.$modal.msgSuccess('调价成功');
      priceDialog.visible = false;
      emit('changed');
      await getList();
      if (detail.visible && detail.data) await loadDetail(detail.data.taskId);
    } finally {
      priceDialog.submitting = false;
    }
  });
};

const handleApprove = async (adj: PriceAdjustVO, pass: boolean) => {
  const text = pass ? '通过' : '驳回';
  let value = '';
  try {
    ({ value } = await ElMessageBox.prompt('请输入审批备注（可不填）', '调价' + text, { inputValue: '', confirmButtonText: text, cancelButtonText: '取消' }));
  } catch {
    return;
  }
  await (pass ? approvePrice : rejectPrice)(adj.adjustId, (value ?? '').trim());
  proxy?.$modal.msgSuccess(text + '成功');
  emit('changed');
  await getList();
  if (detail.data) await loadDetail(detail.data.taskId);
};

// ---- 取消、撤回
const reasonDialog = reactive({ visible: false, submitting: false, type: 'cancel' as 'cancel' | 'withdraw', row: undefined as TaskVO | undefined, reason: '' });
const reasonRules = { reason: [reasonRule('请输入原因')] };

const openReason = (type: 'cancel' | 'withdraw', row: TaskVO) => {
  reasonDialog.type = type;
  reasonDialog.row = row;
  reasonDialog.reason = '';
  reasonDialog.visible = true;
  reasonFormRef.value?.clearValidate();
};

const submitReason = () => {
  reasonFormRef.value?.validate(async (valid: boolean) => {
    if (!valid || !reasonDialog.row) return;
    reasonDialog.submitting = true;
    try {
      const fn = reasonDialog.type === 'cancel' ? cancelTask : withdrawTask;
      await fn(reasonDialog.row.taskId, reasonDialog.reason.trim());
      proxy?.$modal.msgSuccess('操作成功');
      reasonDialog.visible = false;
      emit('changed');
      await getList();
      if (detail.visible && detail.data) await loadDetail(detail.data.taskId);
    } finally {
      reasonDialog.submitting = false;
    }
  });
};

let activated = false;
onActivated(() => {
  if (activated && canApprovePrice.value && !props.round) getList();
  activated = true;
});

onMounted(() => {
  if (props.initialDetail) {
    if (!defaultTenant.value && String(props.initialDetail.roundId) === String(props.round?.roundId)) {
      handleDetail(props.initialDetail);
    }
    return;
  }
  getList();
  if (!props.round) searchRounds('');
});
</script>

<style scoped>
.filter-card { margin-bottom: var(--space-4, 16px); }
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-actions { padding: 16px 16px 0; }
.table-pagination { padding: 0 16px 16px; display: flex; justify-content: flex-end; }
.section-title { margin: 20px 0 8px; font-weight: 600; }
.ratio-text { margin-left: 12px; color: var(--el-text-color-secondary); }
.ratio-text.up { color: var(--el-color-warning); }
</style>
