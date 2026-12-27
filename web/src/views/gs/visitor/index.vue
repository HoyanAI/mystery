<template>
  <div class="app-container p-2">
    <PageHeader title="访问员管理" subtitle="管理访问员的认证审核、停用启用与拉黑" />
    <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
      <SurfaceCard v-show="showSearch" tier="lowest" class="filter-card">
        <el-form ref="queryFormRef" :model="queryParams" :inline="true">
          <el-form-item label="手机号" prop="mobile">
            <el-input v-model="queryParams.mobile" placeholder="请输入手机号" clearable @keyup.enter="handleQuery" />
          </el-form-item>
          <el-form-item label="姓名" prop="realName">
            <el-input v-model="queryParams.realName" placeholder="请输入姓名" clearable @keyup.enter="handleQuery" />
          </el-form-item>
          <el-form-item label="城市" prop="city">
            <el-input v-model="queryParams.city" placeholder="请输入城市" clearable @keyup.enter="handleQuery" />
          </el-form-item>
          <el-form-item label="认证状态" prop="authStatus">
            <el-select v-model="queryParams.authStatus" placeholder="认证状态" clearable style="width: 160px">
              <el-option v-for="opt in authOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="账号状态" prop="status">
            <el-select v-model="queryParams.status" placeholder="账号状态" clearable style="width: 160px">
              <el-option v-for="opt in accountOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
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
            <el-button v-hasPermi="['gs:visitor:export']" type="warning" plain icon="Download" @click="handleExport">导出</el-button>
          </el-col>
          <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
        </el-row>
      </div>
      <el-table v-loading="loading" border :data="visitorList">
        <el-table-column label="手机号" align="center" prop="mobile" width="130" />
        <el-table-column label="昵称" align="center" prop="nickName" show-overflow-tooltip />
        <el-table-column label="姓名" align="center" prop="realName" />
        <el-table-column label="身份证号" align="center" prop="idCard" width="190" />
        <el-table-column label="城市" align="center" prop="city" />
        <el-table-column label="认证状态" align="center" width="100">
          <template #default="scope">
            <el-tag :type="statusMeta(AUTH_STATUS, scope.row.authStatus).type">{{ statusMeta(AUTH_STATUS, scope.row.authStatus).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="通识考试" align="center" width="170">
          <template #default="scope">
            <span v-if="scope.row.examPassedTime">{{ proxy?.parseTime(scope.row.examPassedTime) }}</span>
            <el-tag v-else-if="scope.row.authStatus === 'verified'" type="info">免考</el-tag>
            <el-tag v-else type="warning">未通过</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="账号状态" align="center" width="100">
          <template #default="scope">
            <el-tag :type="statusMeta(ACCOUNT_STATUS, scope.row.status).type">{{ statusMeta(ACCOUNT_STATUS, scope.row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="完成任务数" align="center" prop="completedCount" width="100" />
        <el-table-column label="最近执行日期" align="center" prop="lastExecutedDate" width="120" />
        <el-table-column label="最后登录时间" align="center" prop="loginDate" width="180">
          <template #default="scope">
            <span>{{ proxy?.parseTime(scope.row.loginDate) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" align="center" prop="createTime" width="180">
          <template #default="scope">
            <span>{{ proxy?.parseTime(scope.row.createTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="300" align="center" class-name="small-padding fixed-width" fixed="right">
          <template #default="scope">
            <el-button v-hasPermi="['gs:visitor:query']" link type="primary" icon="View" @click="handleDetail(scope.row)">详情</el-button>
            <template v-if="scope.row.authStatus === 'pending'">
              <el-button v-hasPermi="['gs:visitor:audit']" link type="success" icon="Check" @click="handleApprove(scope.row)">通过</el-button>
              <el-button v-hasPermi="['gs:visitor:audit']" link type="danger" icon="Close" @click="handleReject(scope.row)">驳回</el-button>
            </template>
            <template v-if="scope.row.status !== '2'">
              <el-button
                v-hasPermi="['gs:visitor:edit']"
                link
                type="primary"
                :disabled="statusSaving"
                @click="handleStatus(scope.row)"
              >
                {{ scope.row.status === '0' ? '停用' : '启用' }}
              </el-button>
              <el-button
                v-if="scope.row.status === '1' && cleanupRetries.has(scope.row.visitorId)"
                v-hasPermi="['gs:visitor:edit']"
                link
                type="warning"
                :disabled="statusSaving"
                @click="updateVisitorStatus(scope.row, '1', true)"
              >
                重试收回
              </el-button>
              <el-button v-hasPermi="['gs:blacklist:add']" link type="danger" @click="handleBlacklist(scope.row)">拉黑</el-button>
            </template>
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

    <!-- 详情抽屉 -->
    <el-drawer v-model="drawer.visible" title="访问员详情" size="520px" append-to-body>
      <el-descriptions :column="1" border>
        <el-descriptions-item label="手机号">{{ detail.mobile }}</el-descriptions-item>
        <el-descriptions-item label="昵称">{{ detail.nickName }}</el-descriptions-item>
        <el-descriptions-item label="姓名">{{ detail.realName }}</el-descriptions-item>
        <el-descriptions-item label="身份证号">{{ detail.idCard }}</el-descriptions-item>
        <el-descriptions-item label="城市">{{ detail.city }}</el-descriptions-item>
        <el-descriptions-item label="认证状态">
          <el-tag :type="statusMeta(AUTH_STATUS, detail.authStatus).type">{{ statusMeta(AUTH_STATUS, detail.authStatus).label }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="账号状态">
          <el-tag :type="statusMeta(ACCOUNT_STATUS, detail.status).type">{{ statusMeta(ACCOUNT_STATUS, detail.status).label }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="驳回原因">{{ detail.authRejectReason }}</el-descriptions-item>
        <el-descriptions-item label="提交认证时间">{{ proxy?.parseTime(detail.authSubmitTime) }}</el-descriptions-item>
        <el-descriptions-item label="审核人">{{ detail.authReviewByName || detail.authReviewBy }}</el-descriptions-item>
        <el-descriptions-item label="审核时间">{{ proxy?.parseTime(detail.authReviewTime) }}</el-descriptions-item>
        <el-descriptions-item label="承诺书版本">{{ detail.commitmentVersion }}</el-descriptions-item>
        <el-descriptions-item label="承诺书签署时间">{{ proxy?.parseTime(detail.commitmentSignedTime) }}</el-descriptions-item>
        <el-descriptions-item label="完成任务数">{{ detail.completedCount }}</el-descriptions-item>
        <el-descriptions-item label="退回任务数">{{ detail.returnedCount }}</el-descriptions-item>
        <el-descriptions-item label="撤回任务数">{{ detail.withdrawnCount }}</el-descriptions-item>
        <el-descriptions-item label="放弃任务数">{{ detail.abandonedCount }}</el-descriptions-item>
        <el-descriptions-item label="最近执行日期">{{ detail.lastExecutedDate }}</el-descriptions-item>
        <el-descriptions-item label="最后登录时间">{{ proxy?.parseTime(detail.loginDate) }}</el-descriptions-item>
        <el-descriptions-item label="注册时间">{{ proxy?.parseTime(detail.createTime) }}</el-descriptions-item>
      </el-descriptions>
    </el-drawer>

    <!-- 驳回、拉黑共用的原因对话框 -->
    <el-dialog v-model="dialog.visible" :title="dialog.title" width="500px" append-to-body>
      <el-form ref="reasonFormRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="原因" prop="reason">
          <el-input v-model="form.reason" type="textarea" :rows="4" maxlength="500" show-word-limit placeholder="请输入原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" @click="submitForm">确 定</el-button>
          <el-button @click="cancel">取 消</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsVisitor" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { listVisitor, getVisitor, approveVisitor, rejectVisitor, changeVisitorStatus } from '@/api/gs/visitor';
import { VisitorQuery, VisitorReasonForm, VisitorVO } from '@/api/gs/visitor/types';
import { addBlacklist } from '@/api/gs/blacklist';
import { ElMessageBox } from 'element-plus';
import { ACCOUNT_STATUS, AUTH_STATUS, reasonRule, statusMeta, toOptions } from './status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const authOptions = toOptions(AUTH_STATUS);
const accountOptions = toOptions(ACCOUNT_STATUS);

const visitorList = ref<VisitorVO[]>([]);
const loading = ref(true);
const showSearch = ref(true);
const total = ref(0);
const reasonFormRef = ref<ElFormInstance>();
const queryFormRef = ref<ElFormInstance>();
const statusSaving = ref(false);
const cleanupRetries = reactive(new Set<VisitorVO['visitorId']>());

/** 当前原因对话框的操作类型：驳回或拉黑 */
const action = ref<'reject' | 'blacklist'>('reject');
const current = ref<VisitorVO>();
const detail = ref<Partial<VisitorVO>>({});

const dialog = reactive<DialogOption>({
  visible: false,
  title: ''
});
const drawer = reactive<DialogOption>({
  visible: false,
  title: ''
});

const initFormData: VisitorReasonForm = {
  reason: ''
};

const data = reactive<PageData<VisitorReasonForm, VisitorQuery>>({
  form: { ...initFormData },
  queryParams: {
    pageNum: 1,
    pageSize: 10,
    mobile: '',
    realName: '',
    city: '',
    authStatus: '',
    status: ''
  },
  rules: {
    reason: [reasonRule('原因不能为空')]
  }
});

const { queryParams, form, rules } = toRefs<PageData<VisitorReasonForm, VisitorQuery>>(data);

/** 查询访问员列表 */
const getList = async () => {
  loading.value = true;
  try {
    const res = await listVisitor(queryParams.value);
    visitorList.value = res.rows;
    total.value = res.total;
  } finally {
    loading.value = false;
  }
};

/** 取消按钮 */
const cancel = () => {
  reset();
  dialog.visible = false;
};

/** 表单重置 */
const reset = () => {
  form.value = { ...initFormData };
  reasonFormRef.value?.resetFields();
};

/** 搜索按钮操作 */
const handleQuery = () => {
  queryParams.value.pageNum = 1;
  getList();
};

/** 重置按钮操作 */
const resetQuery = () => {
  queryFormRef.value?.resetFields();
  handleQuery();
};

/** 详情按钮操作 */
const handleDetail = async (row: VisitorVO) => {
  const res = await getVisitor(row.visitorId);
  detail.value = res.data;
  drawer.visible = true;
};

/** 审核通过 */
const handleApprove = async (row: VisitorVO) => {
  await proxy?.$modal.confirm('是否确认通过访问员"' + (row.realName || row.mobile) + '"的认证？');
  await approveVisitor(row.visitorId);
  await getList();
  proxy?.$modal.msgSuccess('操作成功');
};

/** 审核驳回 */
const handleReject = (row: VisitorVO) => {
  reset();
  action.value = 'reject';
  current.value = row;
  dialog.title = '驳回认证';
  dialog.visible = true;
};

/** 拉黑 */
const handleBlacklist = (row: VisitorVO) => {
  reset();
  action.value = 'blacklist';
  current.value = row;
  dialog.title = '拉黑访问员';
  dialog.visible = true;
};

/** 停用或启用 */
const handleStatus = async (row: VisitorVO) => {
  const text = row.status === '0' ? '停用' : '启用';
  const confirmed = await proxy?.$modal.confirm('确认要' + text + '访问员"' + (row.realName || row.mobile) + '"吗？').then(
    () => true,
    () => false
  );
  if (confirmed) {
    await updateVisitorStatus(row, row.status === '0' ? '1' : '0');
  }
};

const updateVisitorStatus = async (row: VisitorVO, status: '0' | '1', retry = false) => {
  statusSaving.value = true;
  try {
    let { data } = await changeVisitorStatus(row.visitorId, status);
    if (data.confirmationRequired) {
      const confirmed = await ElMessageBox.confirm(
        `这名访问员还有 ${data.returnedTaskCount} 个任务等待补正。继续停用后，系统会收回这些任务，保留原答卷和照片，由调度人员决定重新派人或取消任务。确定继续停用吗？`,
        '收回待补正任务',
        { type: 'warning', confirmButtonText: '仍然停用', cancelButtonText: '取消' }
      ).then(
        () => true,
        () => false
      );
      if (!confirmed) return;
      ({ data } = await changeVisitorStatus(row.visitorId, status, true));
    }
    const tasks = Number(data.remainingTaskCount);
    const invitations = Number(data.remainingInvitationCount);
    if (data.cleanupCheckFailed || tasks > 0 || invitations > 0) {
      cleanupRetries.add(row.visitorId);
      const pending = data.cleanupCheckFailed ? '收回结果暂未核实' : `还有 ${tasks} 项任务和 ${invitations} 份邀请待处理`;
      proxy?.$modal.msgWarning(`账号已停用，${pending}。请重试收回。`);
    } else {
      cleanupRetries.delete(row.visitorId);
      proxy?.$modal.msgSuccess(retry ? '收回完成' : status === '1' ? '停用成功' : '启用成功');
    }
    await getList();
  } finally {
    statusSaving.value = false;
  }
};

/** 提交按钮 */
const submitForm = () => {
  reasonFormRef.value?.validate(async (valid: boolean) => {
    if (valid && current.value) {
      const visitorId = current.value.visitorId;
      if (action.value === 'reject') {
        await rejectVisitor(visitorId, form.value.reason.trim());
      } else {
        await addBlacklist({ visitorId, reason: form.value.reason.trim() });
      }
      proxy?.$modal.msgSuccess('操作成功');
      dialog.visible = false;
      await getList();
    }
  });
};

/** 导出按钮操作 */
const handleExport = () => {
  proxy?.download(
    'gs/visitor/export',
    {
      ...queryParams.value
    },
    `visitor_${new Date().getTime()}.xlsx`
  );
};

onMounted(() => {
  getList();
});
</script>

<style scoped>
.filter-card { margin-bottom: var(--space-4, 16px); }
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-actions { padding: 16px 16px 0; }
.table-pagination { padding: 0 16px 16px; display: flex; justify-content: flex-end; }
</style>
