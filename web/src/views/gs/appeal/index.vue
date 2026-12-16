<template>
  <div class="app-container p-2">
    <PageHeader title="申诉" subtitle="门店报告申诉：提交、核查、裁定与结案" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_REPORT" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard tier="lowest" class="filter-card">
        <el-form ref="queryFormRef" :model="queryParams" :inline="true">
          <el-form-item label="状态" prop="status">
            <el-select v-model="queryParams.status" clearable placeholder="全部" style="width: 150px">
              <el-option v-for="o in APPEAL_STATUS_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="轮次" prop="roundId">
            <el-select v-model="queryParams.roundId" clearable filterable remote :remote-method="loadRounds" :loading="roundLoading" placeholder="全部" style="width: 240px">
              <el-option v-for="r in rounds" :key="r.roundId" :label="r.roundName" :value="r.roundId" />
            </el-select>
          </el-form-item>
          <el-form-item label="门店编码" prop="storeCode"><el-input v-model="queryParams.storeCode" clearable style="width: 150px" @keyup.enter="handleQuery" /></el-form-item>
          <el-form-item>
            <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
            <el-button icon="Refresh" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
      </SurfaceCard>

      <SurfaceCard tier="lowest" no-pad class="table-card">
        <el-table v-loading="loading" border :data="list" @row-click="openDetail">
          <el-table-column label="轮次" prop="roundName" show-overflow-tooltip />
          <el-table-column label="门店编码" align="center" prop="storeCode" width="130" />
          <el-table-column label="门店名称" prop="storeName" show-overflow-tooltip />
          <el-table-column label="状态" align="center" width="120">
            <template #default="scope"><el-tag :type="statusMeta(scope.row.status).type">{{ statusMeta(scope.row.status).label }}</el-tag></template>
          </el-table-column>
          <el-table-column label="提交人" align="center" prop="submitterName" width="110" />
          <el-table-column label="提交时间" align="center" width="170">
            <template #default="scope">{{ proxy?.parseTime(scope.row.submitTime) }}</template>
          </el-table-column>
          <el-table-column label="报告版本" align="center" width="110">
            <template #default="scope">v{{ scope.row.reportVersionNo ?? '-' }}{{ scope.row.newVersionNo ? ' → v' + scope.row.newVersionNo : '' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90" align="center" fixed="right">
            <template #default="scope">
              <el-button v-hasPermi="['gs:appeal:query']" link type="primary" @click.stop="openDetail(scope.row)">查看</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-pagination">
          <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
        </div>
      </SurfaceCard>
    </template>

    <el-drawer v-model="drawer.visible" :title="drawer.title" size="75%" append-to-body destroy-on-close @closed="onClosed">
      <div v-loading="detailLoading" class="detail">
        <template v-if="detail">
          <el-steps :active="stepIndex(detail.status)" finish-status="success" align-center class="steps">
            <el-step v-for="s in APPEAL_STEPS" :key="s" :title="s" />
          </el-steps>

          <div class="bar">
            <el-tag :type="statusMeta(detail.status).type" size="large">{{ statusMeta(detail.status).label }}</el-tag>
            <span class="spacer" />
            <el-button v-for="a in actions" :key="a" :type="a === 'adjust' ? 'primary' : a === 'reject' || a === 'close' ? 'danger' : 'default'" :plain="a !== 'adjust'" :loading="acting" @click="doAction(a)">
              {{ ACTION_LABEL[a] }}
            </el-button>
          </div>

          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="轮次">{{ detail.roundName }}</el-descriptions-item>
            <el-descriptions-item label="门店">{{ detail.storeCode }} {{ detail.storeName }}</el-descriptions-item>
            <el-descriptions-item label="提交人">{{ detail.submitterName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="提交时间">{{ proxy?.parseTime(detail.submitTime) }}</el-descriptions-item>
            <el-descriptions-item label="申诉时的报告版本">v{{ detail.reportVersionNo }}</el-descriptions-item>
            <el-descriptions-item label="改分后版本">{{ detail.newVersionNo ? 'v' + detail.newVersionNo : '-' }}</el-descriptions-item>
            <el-descriptions-item label="申诉说明" :span="2"><div class="text">{{ detail.content }}</div></el-descriptions-item>
            <el-descriptions-item v-if="detail.opsNote" label="营运核查说明" :span="2">
              <div class="text">{{ detail.opsNote }}</div>
              <div class="muted">{{ detail.opsByName }} {{ proxy?.parseTime(detail.opsTime) }}</div>
            </el-descriptions-item>
            <el-descriptions-item v-if="detail.decisionNote" label="裁定说明" :span="2">
              <div class="text">{{ detail.decisionNote }}</div>
              <div class="muted">{{ detail.decidedByName }} {{ proxy?.parseTime(detail.decidedTime) }}</div>
            </el-descriptions-item>
            <el-descriptions-item v-if="detail.closeReason" label="关闭原因" :span="2">
              <div class="text">{{ detail.closeReason }}</div>
              <div class="muted">{{ detail.closedByName }} {{ proxy?.parseTime(detail.closedTime) }}</div>
            </el-descriptions-item>
          </el-descriptions>

          <div v-if="adjusting && detail.adjustable" class="section">
            <h4>改分</h4>
            <AppealAdjust :appeal-id="detail.appealId" :questions="detail.adjustable" @done="onAdjusted" @cancel="adjusting = false" />
          </div>

          <div class="section">
            <h4>处理记录</h4>
            <el-empty v-if="!detail.logs?.length" description="暂无记录" :image-size="40" />
            <el-timeline v-else>
              <el-timeline-item v-for="(l, i) in detail.logs" :key="i" :timestamp="proxy?.parseTime(l.operTime)" placement="top">
                <b>{{ logActionText(l.action) }}</b>
                <span class="muted ml-2">{{ l.operatorName }}</span>
                <div v-if="l.reason" class="text">{{ l.reason }}</div>
              </el-timeline-item>
            </el-timeline>
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="noteDlg.visible" :title="noteDlg.title" width="480px" append-to-body destroy-on-close>
      <el-input v-model="noteDlg.text" type="textarea" :rows="4" maxlength="500" show-word-limit :placeholder="(noteDlg.required ? '请填写' : '可选：') + noteDlg.label" />
      <template #footer>
        <el-button @click="noteDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="submitNote">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsAppeal" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import AppealAdjust from './components/AppealAdjust.vue';
import { acceptAppeal, checkAppeal, closeAppeal, confirmAppeal, getAppeal, listAppealRoundOptions, listAppeals, rejectAppeal, withdrawAppeal } from '@/api/gs/appeal';
import type { AppealDetail, AppealQuery, AppealRow } from '@/api/gs/appeal/types';
import { checkPermi } from '@/utils/permission';
import { ask } from '../common/confirm';
import { BRAND_TENANT_TIP_REPORT, isDefaultTenant } from '../common/tenant';
import { useRemoteOptions } from '../common/remoteOptions';
import { ACTION_LABEL, APPEAL_STATUS_OPTIONS, APPEAL_STEPS, availableActions, logActionText, noteLabel, noteRequired, statusMeta, stepIndex, validateNote } from './appeal';
import type { AppealAction } from './appeal';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const route = useRoute();
const defaultTenant = computed(() => isDefaultTenant());

const list = ref<AppealRow[]>([]);
const loading = ref(false);
const total = ref(0);
const queryFormRef = ref<ElFormInstance>();
const queryParams = ref<AppealQuery>({ pageNum: 1, pageSize: 10, status: undefined, roundId: undefined, storeCode: '' });
const { options: rounds, loading: roundLoading, search: loadRounds } = useRemoteOptions(
  listAppealRoundOptions, (r) => r.roundId, computed(() => queryParams.value.roundId)
);

const drawer = reactive<{ visible: boolean; title: string }>({ visible: false, title: '申诉详情' });
const detail = ref<AppealDetail>();
const detailLoading = ref(false);
const adjusting = ref(false);
const acting = ref(false);
const noteDlg = reactive<{ visible: boolean; title: string; label: string; text: string; required: boolean; action?: AppealAction }>({ visible: false, title: '', label: '', text: '', required: true });
let seq = 0;

const actions = computed(() => (detail.value ? availableActions(detail.value.actions, (p) => checkPermi([p])) : []));

const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listAppeals(queryParams.value);
    list.value = res.rows;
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

const loadDetail = async (id: number | string) => {
  const my = ++seq;
  detailLoading.value = true;
  try {
    const res = await getAppeal(id);
    if (my !== seq) return;
    detail.value = res.data;
    drawer.title = `申诉：${res.data.storeCode} ${res.data.storeName}`;
  } finally {
    if (my === seq) detailLoading.value = false;
  }
};
const openDetail = (row: { appealId: number | string }) => {
  if (!checkPermi(['gs:appeal:query'])) return;
  detail.value = undefined;
  adjusting.value = false;
  drawer.visible = true;
  loadDetail(row.appealId);
};
const onClosed = () => {
  seq++;
  adjusting.value = false;
};
const refreshAll = async () => {
  if (detail.value) await loadDetail(detail.value.appealId);
  getList();
};
const onAdjusted = () => {
  adjusting.value = false;
  refreshAll();
};

const run = async (fn: () => Promise<unknown>, okMsg: string) => {
  acting.value = true;
  try {
    await fn();
    proxy?.$modal.msgSuccess(okMsg);
    await refreshAll();
    return true;
  } catch {
    return false;
  } finally {
    acting.value = false;
  }
};

const doAction = async (a: AppealAction) => {
  if (!detail.value) return;
  const id = detail.value.appealId;
  if (a === 'adjust') {
    adjusting.value = true;
    return;
  }
  const label = noteLabel(a);
  if (label) {
    Object.assign(noteDlg, { visible: true, title: ACTION_LABEL[a], label, text: '', required: noteRequired(a), action: a });
    return;
  }
  const tip = a === 'withdraw' ? '确认撤回该申诉？撤回后工单关闭。' : a === 'confirm' ? '确认结案？' : '确认受理该申诉？';
  if (!(await ask(proxy?.$modal.confirm(tip)))) return;
  const fn = a === 'withdraw' ? withdrawAppeal : a === 'confirm' ? confirmAppeal : acceptAppeal;
  await run(() => fn(id), ACTION_LABEL[a] + '成功');
};

const submitNote = async () => {
  if (!detail.value || !noteDlg.action) return;
  const err = noteDlg.required ? validateNote(noteDlg.text, noteDlg.label) : '';
  if (err) return proxy?.$modal.msgWarning(err);
  const id = detail.value.appealId;
  const text = noteDlg.text.trim();
  const a = noteDlg.action;
  const fn = a === 'check' ? checkAppeal : a === 'reject' ? rejectAppeal : closeAppeal;
  if (await run(() => fn(id, text), ACTION_LABEL[a] + '成功')) noteDlg.visible = false;
};

onMounted(async () => {
  if (defaultTenant.value) return;
  loadRounds();
  await getList();
  const id = route.query.appealId;
  if (id) openDetail({ appealId: String(Array.isArray(id) ? id[0] : id) });
});
</script>

<style scoped>
.steps { margin-bottom: 16px; }
.bar { display: flex; align-items: center; margin-bottom: 12px; }
.spacer { flex: 1; }
.text { white-space: pre-wrap; word-break: break-all; }
.muted { color: var(--el-text-color-secondary); font-size: 12px; }
.ml-2 { margin-left: 8px; }
.section { margin-top: 16px; }
.section h4 { margin: 0 0 8px; }
</style>
