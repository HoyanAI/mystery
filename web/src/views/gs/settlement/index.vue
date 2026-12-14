<template>
  <div class="app-container p-2">
    <PageHeader title="结算条目" subtitle="放行后自动生成的任务结算与手工补偿；待结算条目可生成工资表" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_SETTLEMENT" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
        <SurfaceCard v-show="showSearch" tier="lowest" class="filter-card">
          <el-form ref="queryFormRef" :model="queryParams" :inline="true">
            <el-form-item label="轮次" prop="roundId">
              <el-select v-model="queryParams.roundId" placeholder="全部轮次" clearable filterable style="width: 220px">
                <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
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
                :remote-method="searchVisitors"
                :loading="visitorLoading"
                style="width: 180px"
              >
                <el-option v-for="v in visitors" :key="v.visitorId" :label="visitorLabel(v)" :value="v.visitorId" />
              </el-select>
            </el-form-item>
            <el-form-item label="状态" prop="status">
              <el-select v-model="queryParams.status" placeholder="全部" clearable style="width: 120px">
                <el-option v-for="opt in statusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
              </el-select>
            </el-form-item>
            <el-form-item label="类型" prop="kind">
              <el-select v-model="queryParams.kind" placeholder="全部" clearable style="width: 120px">
                <el-option v-for="opt in kindOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
              </el-select>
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
          <el-row :gutter="10" class="mb8">
            <el-col :span="1.5">
              <el-button v-hasPermi="['gs:settlement:add']" type="primary" plain icon="Plus" @click="handleAdd">新增补偿</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button v-hasPermi="['gs:settlement:export']" type="success" plain icon="Document" @click="handleGenerate">生成工资表</el-button>
            </el-col>
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </el-row>
        </div>
        <el-table v-loading="loading" border :data="itemList">
          <el-table-column label="类型" align="center" width="100">
            <template #default="scope">
              <el-tag :type="statusMeta(SETTLEMENT_KIND, scope.row.kind).type">{{ statusMeta(SETTLEMENT_KIND, scope.row.kind).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="轮次" align="center" prop="roundName" show-overflow-tooltip />
          <el-table-column label="门店" align="center" show-overflow-tooltip>
            <template #default="scope">{{ scope.row.storeCode }} {{ scope.row.storeName }}</template>
          </el-table-column>
          <el-table-column label="访问员" align="center" width="140">
            <template #default="scope">{{ scope.row.visitorName }}<br /><span class="mobile">{{ scope.row.mobile }}</span></template>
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
          <el-table-column label="操作" width="80" align="center" fixed="right">
            <template #default="scope">
              <el-button
                v-if="scope.row.kind === 'compensation' && scope.row.status === 'pending'"
                v-hasPermi="['gs:settlement:remove']"
                link
                type="danger"
                icon="Delete"
                @click="handleDelete(scope.row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-pagination">
          <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
        </div>
      </SurfaceCard>
    </template>

    <!-- 新增补偿 -->
    <el-dialog v-model="dialog.visible" title="新增补偿" width="560px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="轮次" prop="roundId">
          <el-select v-model="form.roundId" placeholder="先选择轮次" filterable style="width: 100%" @change="handleRoundChange">
            <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
          </el-select>
        </el-form-item>
        <el-form-item label="任务" prop="taskId">
          <el-select v-model="form.taskId" placeholder="选择已放行的任务" :disabled="!form.roundId" :loading="taskLoading" filterable style="width: 100%" @change="handleTaskChange">
            <el-option v-for="t in tasks" :key="t.taskId" :label="t.storeCode + ' ' + t.storeName + (t.visitorName ? '（' + t.visitorName + '）' : '')" :value="t.taskId" />
          </el-select>
        </el-form-item>
        <el-form-item label="访问员" prop="visitorId">
          <el-select v-model="form.visitorId" placeholder="默认为任务承接人，可搜索更换" filterable remote reserve-keyword :remote-method="searchVisitors" :loading="visitorLoading" style="width: 100%">
            <el-option v-for="v in visitors" :key="v.visitorId" :label="visitorLabel(v)" :value="v.visitorId" />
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
          <el-button type="primary" :loading="dialog.submitting" @click="submitForm">确 定</el-button>
          <el-button @click="dialog.visible = false">取 消</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 生成工资表 -->
    <el-dialog v-model="gen.visible" title="生成工资表" width="520px" append-to-body>
      <el-form label-width="80px">
        <el-form-item label="范围">
          <el-select v-model="gen.roundId" placeholder="全部轮次" clearable filterable style="width: 100%" @change="loadSummary">
            <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="gen.remark" maxlength="200" show-word-limit placeholder="选填" />
        </el-form-item>
      </el-form>
      <el-alert v-loading="gen.loading" :type="gen.summary && Number(gen.summary.itemCount) > 0 ? 'info' : 'warning'" show-icon :closable="false">
        <template #title>
          <template v-if="gen.summary">
            将纳入 {{ gen.summary.itemCount }} 条待结算条目，涉及 {{ gen.summary.visitorCount }} 位访问员，合计 {{ formatAmount(gen.summary.totalAmount) }} 元
          </template>
          <template v-else>正在统计……</template>
        </template>
      </el-alert>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" :loading="gen.submitting" :disabled="!gen.summary || Number(gen.summary.itemCount) <= 0" @click="submitGenerate">生成</el-button>
          <el-button @click="gen.visible = false">取 消</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsSettlement" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { addCompensation, createBatch, delCompensation, getSettlementPending, listSettlementItems } from '@/api/gs/settlement';
import { CompensationForm, SettlementItemQuery, SettlementItemVO, SettlementPending } from '@/api/gs/settlement/types';
import { listRound } from '@/api/gs/round';
import { RoundVO } from '@/api/gs/round/types';
import { listTask } from '@/api/gs/task';
import { TaskVO } from '@/api/gs/task/types';
import { listVisitor } from '@/api/gs/visitor';
import { VisitorVO } from '@/api/gs/visitor/types';
import { ask } from '../common/confirm';
import { isDefaultTenant } from '../common/tenant';
import { toOptions, statusMeta } from '../visitor/status';
import { BATCH_PATH, BRAND_TENANT_TIP_SETTLEMENT, COMPENSATION_MAX, COMPENSATION_MIN, REASON_MAX, SETTLEMENT_KIND, SETTLEMENT_STATUS, batchConfirmText, formatAmount, validateCompensationAmount, validateReason } from './settlement';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const router = useRouter();

const defaultTenant = computed(() => isDefaultTenant());
const statusOptions = toOptions(SETTLEMENT_STATUS);
const kindOptions = toOptions(SETTLEMENT_KIND);

const itemList = ref<SettlementItemVO[]>([]);
const loading = ref(false);
const showSearch = ref(true);
const total = ref(0);
const queryFormRef = ref<ElFormInstance>();
const formRef = ref<ElFormInstance>();

const queryParams = ref<SettlementItemQuery>({ pageNum: 1, pageSize: 10, roundId: undefined, visitorId: undefined, status: '', kind: '' });

// ---- 轮次、访问员选项
const rounds = ref<RoundVO[]>([]);
const loadRounds = async () => {
  if (defaultTenant.value) return;
  const res = await listRound({ pageNum: 1, pageSize: 100 });
  rounds.value = res.rows;
};

const visitors = ref<VisitorVO[]>([]);
const visitorLoading = ref(false);
const visitorLabel = (v: VisitorVO) => (v.realName || v.nickName || '') + (v.mobile ? '（' + v.mobile + '）' : '');
const searchVisitors = async (keyword = '') => {
  visitorLoading.value = true;
  try {
    const res = await listVisitor({ pageNum: 1, pageSize: 30, realName: keyword } as any);
    const keep = (id: unknown) => visitors.value.filter((v) => String(v.visitorId) === String(id) && !res.rows.some((r) => r.visitorId === v.visitorId));
    visitors.value = [...keep(queryParams.value.visitorId), ...keep(form.value.visitorId), ...res.rows];
  } finally {
    visitorLoading.value = false;
  }
};

// ---- 列表
const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listSettlementItems(queryParams.value);
    itemList.value = res.rows;
    total.value = res.total;
  } finally {
    loading.value = false;
  }
};
const handleQuery = () => {
  queryParams.value.pageNum = 1;
  getList();
};
const resetQuery = () => {
  queryFormRef.value?.resetFields();
  handleQuery();
};

const gotoBatch = (batchId: number | string) => {
  router.push({ path: BATCH_PATH, query: { batchId: String(batchId) } });
};

// ---- 补偿
const dialog = reactive({ visible: false, submitting: false });
const tasks = ref<TaskVO[]>([]);
const taskLoading = ref(false);
const form = ref<CompensationForm & { roundId?: number | string }>({ roundId: undefined, taskId: undefined, visitorId: undefined, amount: undefined, reason: '' });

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
  tasks.value = [];
  dialog.visible = true;
  formRef.value?.clearValidate();
  searchVisitors('');
};

const handleRoundChange = async () => {
  form.value.taskId = undefined;
  form.value.visitorId = undefined;
  tasks.value = [];
  if (!form.value.roundId) return;
  taskLoading.value = true;
  try {
    const res = await listTask({ pageNum: 1, pageSize: 200, roundId: form.value.roundId, status: 'released' });
    tasks.value = res.rows;
  } finally {
    taskLoading.value = false;
  }
};

const handleTaskChange = () => {
  const t = tasks.value.find((x) => String(x.taskId) === String(form.value.taskId));
  if (t?.visitorId === undefined || t?.visitorId === null) return;
  form.value.visitorId = t.visitorId;
  if (!visitors.value.some((v) => String(v.visitorId) === String(t.visitorId))) {
    visitors.value.unshift({ visitorId: t.visitorId, realName: t.visitorName ?? '', mobile: '' } as VisitorVO);
  }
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

const loadSummary = async () => {
  gen.summary = null;
  gen.loading = true;
  try {
    const res = await getSettlementPending(gen.roundId);
    gen.summary = res.data;
  } finally {
    gen.loading = false;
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
  const roundName = rounds.value.find((r) => String(r.roundId) === String(gen.roundId))?.roundName;
  if (!(await ask(proxy?.$modal.confirm(batchConfirmText(Number(gen.summary.itemCount), gen.summary.totalAmount, roundName, Number(gen.summary.visitorCount)))))) return;
  gen.submitting = true;
  try {
    const res = await createBatch({ roundId: gen.roundId, remark: gen.remark.trim() || undefined });
    proxy?.$modal.msgSuccess('已生成工资表 ' + res.data.batchNo);
    gen.visible = false;
    gotoBatch(res.data.batchId);
  } finally {
    gen.submitting = false;
  }
};

onMounted(() => {
  getList();
  loadRounds();
  searchVisitors('');
});
</script>

<style scoped>
.filter-card { margin-bottom: var(--space-4, 16px); }
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-actions { padding: 16px 16px 0; }
.table-pagination { padding: 0 16px 16px; display: flex; justify-content: flex-end; }
.mobile { color: var(--el-text-color-secondary); font-size: 12px; }
</style>
