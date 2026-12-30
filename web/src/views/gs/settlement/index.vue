<template>
  <div class="list-page">
    <PageHeader v-if="defaultTenant" title="结算条目" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_SETTLEMENT" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
        <SurfaceCard v-show="showSearch" class="filter-card">
          <el-form :model="queryParams" :inline="true">
            <el-form-item label="轮次" prop="roundId">
              <el-select v-model="queryParams.roundId" placeholder="全部轮次" clearable filterable remote :remote-method="itemRounds.search"
                :loading="itemRounds.state.loading" @change="handleFilterRoundChange">
                <el-option v-for="r in itemRounds.state.rows" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
                <template v-if="itemRounds.state.hasMore" #footer>
                  <el-button link type="primary" @click="itemRounds.more">加载更多轮次</el-button>
                </template>
              </el-select>
            </el-form-item>
            <el-form-item label="访问员" prop="visitorId">
              <el-select
                v-model="queryParams.visitorId"
                placeholder="输入姓名搜索"
                clearable
                filterable
                remote
                reserve-keyword
                :remote-method="itemVisitors.search"
                :loading="itemVisitors.state.loading"
              >
                <el-option v-for="v in itemVisitors.state.rows" :key="v.visitorId" :label="v.visitorName" :value="v.visitorId" />
                <template v-if="itemVisitors.state.hasMore" #footer>
                  <el-button link type="primary" @click="itemVisitors.more">加载更多访问员</el-button>
                </template>
              </el-select>
            </el-form-item>
            <el-form-item label="状态" prop="status">
              <el-select v-model="queryParams.status" placeholder="全部" clearable>
                <el-option v-for="opt in statusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
              </el-select>
            </el-form-item>
            <ListFilterActions :values="[queryParams.kind]" :loading="loading">
              <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
              <el-button @click="resetQuery">重置</el-button>
              <template #more>
                <el-form-item label="类型" prop="kind">
                  <el-select v-model="queryParams.kind" placeholder="全部" clearable>
                    <el-option v-for="opt in kindOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
                  </el-select>
                </el-form-item>
              </template>
            </ListFilterActions>
          </el-form>
        </SurfaceCard>
      </transition>

      <SurfaceCard class="table-card">
        <PageHeader title="结算条目" :total="total" subtitle="放行后自动生成任务结算，待结算条目可生成工资表">
          <template #actions>
            <el-button v-hasPermi="['gs:settlement:add']" icon="Plus" @click="handleAdd">新增补偿</el-button>
            <el-button v-hasPermi="['gs:settlement:export']" type="primary" icon="Document" @click="handleGenerate">生成工资表</el-button>
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </template>
        </PageHeader>
        <el-table v-loading="loading" border :data="itemList">
          <el-table-column label="访问员" min-width="140">
            <template #default="scope">{{ scope.row.visitorName || '—' }}<br /><span class="meta">{{ scope.row.mobile || '—' }}</span></template>
          </el-table-column>
          <el-table-column label="轮次" prop="roundName" min-width="140" show-overflow-tooltip />
          <el-table-column label="门店" min-width="160">
            <template #default="scope">{{ scope.row.storeName || '—' }}<br /><span class="meta">{{ scope.row.storeCode || '—' }}</span></template>
          </el-table-column>
          <el-table-column label="类型" align="center" width="100">
            <template #default="scope">
              <el-tag :type="statusMeta(SETTLEMENT_KIND, scope.row.kind).type">{{ statusMeta(SETTLEMENT_KIND, scope.row.kind).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="金额（元）" align="right" width="110">
            <template #default="scope">{{ formatAmount(scope.row.amount) }}</template>
          </el-table-column>
          <el-table-column label="状态" align="center" width="90">
            <template #default="scope">
              <el-tag :type="statusMeta(SETTLEMENT_STATUS, scope.row.status).type">{{ statusMeta(SETTLEMENT_STATUS, scope.row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="批次号" align="center" width="130">
            <template #default="scope">
              <el-button v-if="scope.row.batchId" link type="primary" @click="gotoBatch(scope.row.batchId)">{{ scope.row.batchNo }}</el-button>
              <span v-else>—</span>
            </template>
          </el-table-column>
          <el-table-column label="原因" align="center" prop="reason" show-overflow-tooltip />
          <el-table-column label="创建时间" align="center" width="170">
            <template #default="scope">{{ proxy?.parseTime(scope.row.createTime) }}</template>
          </el-table-column>
          <el-table-column v-if="showActions" label="操作" width="80" align="center" fixed="right">
            <template #default="scope">
              <el-button
                v-if="isPendingCompensation(scope.row)"
                v-hasPermi="removePermission"
                link
                type="danger"
                icon="Delete"
                @click="handleDelete(scope.row)"
              >
                删除
              </el-button>
              <span v-else>—</span>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-pagination">
          <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
        </div>
      </SurfaceCard>
    </template>

    <!-- 新增补偿 -->
    <el-dialog v-model="dialog.visible" title="新增补偿" width="min(560px, 94vw)" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="轮次" prop="roundId">
          <el-select v-model="form.roundId" placeholder="搜索轮次" filterable remote :remote-method="compensationRounds.search"
            :loading="compensationRounds.state.loading" style="width: 100%" @change="handleRoundChange">
            <el-option v-for="r in compensationRounds.state.rows" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
            <template v-if="compensationRounds.state.hasMore" #footer>
              <el-button link type="primary" @click="compensationRounds.more">加载更多轮次</el-button>
            </template>
          </el-select>
        </el-form-item>
        <el-form-item label="任务" prop="taskId">
          <el-select v-model="form.taskId" placeholder="输入店码或店名搜索" :disabled="!form.roundId" filterable remote
            :remote-method="compensationTasks.search" :loading="compensationTasks.state.loading" :validate-event="false"
            style="width: 100%" @change="handleTaskChange">
            <el-option v-for="t in compensationTasks.state.rows" :key="t.taskId" :label="t.storeCode + ' ' + t.storeName" :value="t.taskId" />
            <template v-if="compensationTasks.state.hasMore" #footer>
              <el-button link type="primary" @click="compensationTasks.more">加载更多任务</el-button>
            </template>
          </el-select>
        </el-form-item>
        <el-form-item label="访问员" prop="visitorId">
          <el-select v-model="form.visitorId" placeholder="选择承接过此任务的访问员" :disabled="!form.taskId" filterable remote
            :remote-method="compensationVisitors.search" :loading="compensationVisitors.state.loading" :validate-event="false"
            style="width: 100%" @change="formRef?.clearValidate('visitorId')">
            <el-option v-for="v in compensationVisitors.state.rows" :key="v.visitorId" :label="v.visitorName" :value="v.visitorId" />
            <template v-if="compensationVisitors.state.hasMore" #footer>
              <el-button link type="primary" @click="compensationVisitors.more">加载更多访问员</el-button>
            </template>
          </el-select>
        </el-form-item>
        <el-form-item label="金额（元）" prop="amount">
          <el-input-number v-model="form.amount" :min="COMPENSATION_MIN" :max="COMPENSATION_MAX" :precision="2" :step="10" controls-position="right" style="width: 200px" />
        </el-form-item>
        <el-form-item label="原因" prop="reason">
          <el-input v-model="form.reason" type="textarea" :rows="3" :maxlength="REASON_MAX" show-word-limit placeholder="请说明补偿原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="dialog.visible = false">取 消</el-button>
          <el-button type="primary" :loading="dialog.submitting" @click="submitForm">确 定</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 生成工资表 -->
    <el-dialog v-model="gen.visible" title="生成工资表" width="min(560px, 94vw)" append-to-body>
      <el-form label-width="80px">
        <el-form-item label="范围">
          <el-select v-model="gen.roundId" placeholder="全部轮次" clearable filterable remote :remote-method="itemRounds.search"
            :loading="itemRounds.state.loading" style="width: 100%" @change="loadSummary">
            <el-option v-for="r in itemRounds.state.rows" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
            <template v-if="itemRounds.state.hasMore" #footer>
              <el-button link type="primary" @click="itemRounds.more">加载更多轮次</el-button>
            </template>
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="gen.remark" maxlength="200" show-word-limit placeholder="选填" />
        </el-form-item>
      </el-form>
      <div v-loading="gen.loading" class="generation-summary">
        <div class="summary-scope">生成范围：{{ generationScope }}</div>
        <div v-if="gen.summary" class="summary-metrics">
          <div><span>待结算条目数</span><strong>{{ gen.summary.itemCount }}</strong></div>
          <div><span>涉及访问员数</span><strong>{{ gen.summary.visitorCount }}</strong></div>
          <div><span>合计（元）</span><strong>{{ formatAmount(gen.summary.totalAmount) }}</strong></div>
        </div>
        <el-empty v-else-if="!gen.loading" description="暂未取得统计，请重新选择范围" />
      </div>
      <el-alert class="generation-tip" title="访问员和条目类型筛选仅用于列表查询；本次生成涵盖所选轮次全部待结算条目。" type="info" show-icon :closable="false" />
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="gen.visible = false">取 消</el-button>
          <el-button type="primary" :loading="gen.submitting" :disabled="gen.loading || !gen.summary || Number(gen.summary.itemCount) <= 0" @click="submitGenerate">生成</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsSettlement" lang="ts">
import ListFilterActions from '@/components/common/ListFilterActions.vue';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import {
  addCompensation, createBatch, delCompensation, getSettlementPending,
  listCompensationRoundOptions, listCompensationTaskOptions, listCompensationVisitorOptions,
  listSettlementItems, listSettlementRoundOptions, listSettlementVisitorOptions
} from '@/api/gs/settlement';
import {
  CompensationForm, CompensationTaskOption, SettlementItemQuery, SettlementItemVO, SettlementPending,
  SettlementRoundOption, SettlementVisitorOption
} from '@/api/gs/settlement/types';
import { useDynamicTenantStore } from '@/store/modules/dynamicTenant';
import { checkPermi } from '@/utils/permission';
import { ask } from '../common/confirm';
import { isDefaultTenant } from '../common/tenant';
import { toOptions, statusMeta } from '../visitor/status';
import { useOptionSearch } from './optionSearch';
import { BATCH_PATH, BRAND_TENANT_TIP_SETTLEMENT, COMPENSATION_MAX, COMPENSATION_MIN, REASON_MAX, SETTLEMENT_KIND, SETTLEMENT_STATUS, batchConfirmText, formatAmount, validateCompensationAmount, validateReason } from './settlement';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const router = useRouter();
const tenant = useDynamicTenantStore();

const defaultTenant = computed(() => isDefaultTenant());
const statusOptions = toOptions(SETTLEMENT_STATUS);
const kindOptions = toOptions(SETTLEMENT_KIND);

const itemList = ref<SettlementItemVO[]>([]);
const removePermission = ['gs:settlement:remove'];
const isPendingCompensation = (row: SettlementItemVO) => row.kind === 'compensation' && row.status === 'pending';
const showActions = computed(() => checkPermi(removePermission) && itemList.value.some(isPendingCompensation));
const loading = ref(false);
const showSearch = ref(true);
const total = ref(0);
const formRef = ref<ElFormInstance>();

const initialQuery = (): SettlementItemQuery => ({ pageNum: 1, pageSize: 10, roundId: undefined, visitorId: undefined, status: 'pending', kind: '' });
const queryParams = ref(initialQuery());

// ---- 轮次、访问员选项
const itemRounds = useOptionSearch<SettlementRoundOption>(listSettlementRoundOptions, (row) => row.roundId,
  () => [queryParams.value.roundId, gen.roundId]);
const itemVisitors = useOptionSearch<SettlementVisitorOption>(
  (query) => listSettlementVisitorOptions({ ...query, roundId: queryParams.value.roundId }),
  (row) => row.visitorId,
  () => [queryParams.value.visitorId]
);

const handleFilterRoundChange = () => {
  queryParams.value.visitorId = undefined;
  itemVisitors.reset();
  return itemVisitors.search();
};

// ---- 列表
let listRequestId = 0;
const getList = async () => {
  const requestId = ++listRequestId;
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listSettlementItems(queryParams.value);
    if (requestId !== listRequestId) return;
    itemList.value = res.rows;
    total.value = res.total;
  } finally {
    if (requestId === listRequestId) loading.value = false;
  }
};
const handleQuery = () => {
  queryParams.value.pageNum = 1;
  getList();
};
const resetQuery = () => {
  queryParams.value = { ...initialQuery(), pageSize: queryParams.value.pageSize };
  handleFilterRoundChange();
  handleQuery();
};

const gotoBatch = (batchId: number | string) => {
  router.push({ path: BATCH_PATH, query: { batchId: String(batchId) } });
};

// ---- 补偿
const dialog = reactive({ visible: false, submitting: false });
const form = ref<CompensationForm & { roundId?: number | string }>({ roundId: undefined, taskId: undefined, visitorId: undefined, amount: undefined, reason: '' });
const compensationRounds = useOptionSearch<SettlementRoundOption>(listCompensationRoundOptions, (row) => row.roundId,
  () => [form.value.roundId]);
const compensationTasks = useOptionSearch<CompensationTaskOption>(
  (query) => listCompensationTaskOptions({ ...query, roundId: form.value.roundId! }),
  (row) => row.taskId,
  () => [form.value.taskId]
);
const compensationVisitors = useOptionSearch<SettlementVisitorOption>(
  (query) => listCompensationVisitorOptions({ ...query, taskId: form.value.taskId! }),
  (row) => row.visitorId,
  () => [form.value.visitorId]
);

const fieldRule = (check: (v: unknown) => string) => ({
  validator: (_r: unknown, v: unknown, cb: (e?: Error) => void) => {
    const msg = check(v);
    cb(msg ? new Error(msg) : undefined);
  },
  trigger: 'blur'
});
const rules = {
  roundId: [{ required: true, message: '请选择轮次', trigger: 'change' }],
  taskId: [{ required: true, message: '请选择任务', trigger: 'change' }],
  visitorId: [{ required: true, message: '请选择访问员', trigger: 'change' }],
  amount: [fieldRule(validateCompensationAmount)],
  reason: [fieldRule(validateReason)]
};

const handleAdd = () => {
  form.value = { roundId: undefined, taskId: undefined, visitorId: undefined, amount: undefined, reason: '' };
  compensationRounds.reset();
  compensationTasks.reset();
  compensationVisitors.reset();
  dialog.visible = true;
  formRef.value?.clearValidate();
  return compensationRounds.search();
};

const handleRoundChange = () => {
  form.value.taskId = undefined;
  form.value.visitorId = undefined;
  compensationTasks.reset();
  compensationVisitors.reset();
  formRef.value?.clearValidate(['taskId', 'visitorId']);
  if (form.value.roundId) return compensationTasks.search();
};

const handleTaskChange = () => {
  form.value.visitorId = undefined;
  compensationVisitors.reset();
  formRef.value?.clearValidate(['taskId', 'visitorId']);
  if (!form.value.taskId) return;
  const task = compensationTasks.state.rows.find((row) => String(row.taskId) === String(form.value.taskId));
  if (task?.visitorId != null && task.visitorName) {
    form.value.visitorId = task.visitorId;
    compensationVisitors.seed({ visitorId: task.visitorId, visitorName: task.visitorName });
  }
  return compensationVisitors.search();
};

const submitForm = () => {
  formRef.value?.validate(async (valid: boolean) => {
    if (!valid) return;
    dialog.submitting = true;
    try {
      await addCompensation({ taskId: form.value.taskId, visitorId: form.value.visitorId, amount: form.value.amount, reason: (form.value.reason ?? '').trim() });
      proxy?.$modal.msgSuccess('操作成功');
      dialog.visible = false;
      await getList();
    } finally {
      dialog.submitting = false;
    }
  });
};

const handleDelete = async (row: SettlementItemVO) => {
  if (!(await ask(proxy?.$modal.confirm('是否确认删除这条补偿（' + row.visitorName + '，' + formatAmount(row.amount) + ' 元）？')))) return;
  await delCompensation(row.itemId);
  await getList();
  proxy?.$modal.msgSuccess('删除成功');
};

// ---- 生成工资表
const gen = reactive({ visible: false, loading: false, submitting: false, roundId: undefined as number | string | undefined, remark: '', summary: null as SettlementPending | null });

const generationScope = computed(() => gen.roundId == null || gen.roundId === '' ? '全部轮次' :
  itemRounds.state.rows.find((r) => String(r.roundId) === String(gen.roundId))?.roundName || String(gen.roundId));
let summaryRequest = 0;
const loadSummary = async () => {
  const requestId = ++summaryRequest;
  const roundId = gen.roundId;
  const tenantId = tenant.tenantId;
  gen.summary = null;
  gen.loading = true;
  try {
    const res = await getSettlementPending(roundId);
    if (requestId === summaryRequest && gen.visible && roundId === gen.roundId && tenantId === tenant.tenantId) gen.summary = res.data;
  } finally {
    if (requestId === summaryRequest) gen.loading = false;
  }
};

const handleGenerate = () => {
  gen.roundId = queryParams.value.roundId;
  gen.remark = '';
  gen.visible = true;
  loadSummary();
};

const submitGenerate = async () => {
  if (!gen.summary) return;
  const roundName = gen.roundId == null || gen.roundId === '' ? undefined : generationScope.value;
  if (!(await ask(proxy?.$modal.confirm(batchConfirmText(Number(gen.summary.itemCount), gen.summary.totalAmount, roundName, Number(gen.summary.visitorCount)))))) return;
  gen.submitting = true;
  try {
    const res = await createBatch({ roundId: gen.roundId, remark: gen.remark.trim() || undefined });
    proxy?.$modal.msgSuccess('已生成工资表 ' + res.data.batchNo);
    gen.visible = false;
    gotoBatch(res.data.batchId);
    void getList();
  } finally {
    gen.submitting = false;
  }
};

watch(() => tenant.tenantId, () => {
  queryParams.value = initialQuery();
  itemList.value = [];
  total.value = 0;
  loading.value = false;
  dialog.visible = false;
  gen.visible = false;
  itemRounds.reset();
  itemVisitors.reset();
  compensationRounds.reset();
  compensationTasks.reset();
  compensationVisitors.reset();
  getList();
  if (!defaultTenant.value) {
    itemRounds.search();
    itemVisitors.search();
  }
}, { immediate: true });
</script>

<style scoped>
.meta { color: var(--text-muted); font-size: var(--fs-meta); }
.generation-summary { border-radius: var(--radius-sm); padding: var(--space-4); background: var(--surface-container-low); }
.summary-scope { font-weight: 600; margin-bottom: var(--space-3); overflow-wrap: anywhere; }
.summary-metrics { display: flex; flex-wrap: wrap; gap: var(--space-4); }
.summary-metrics > div { flex: 1 1 max-content; display: flex; flex-direction: column; gap: var(--space-1); }
.summary-metrics span { color: var(--text-secondary); font-size: var(--fs-meta); }
.summary-metrics strong { font-size: var(--fs-page-title); font-variant-numeric: tabular-nums; color: var(--text-primary); }
.generation-tip { margin-top: var(--space-3); }
</style>
