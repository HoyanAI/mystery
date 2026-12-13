<template>
  <div class="app-container p-2">
    <PageHeader title="平台黑名单" subtitle="管理被平台拉黑的身份证号" />
    <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
      <SurfaceCard v-show="showSearch" tier="lowest" class="filter-card">
        <el-form ref="queryFormRef" :model="queryParams" :inline="true">
          <el-form-item label="姓名" prop="realName">
            <el-input v-model="queryParams.realName" placeholder="请输入姓名" clearable @keyup.enter="handleQuery" />
          </el-form-item>
          <el-form-item label="状态" prop="status">
            <el-select v-model="queryParams.status" placeholder="状态" clearable style="width: 160px">
              <el-option v-for="opt in statusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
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
            <el-button v-hasPermi="['gs:blacklist:add']" type="primary" plain icon="Plus" @click="handleAdd">按身份证号拉黑</el-button>
          </el-col>
          <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
        </el-row>
      </div>
      <el-table v-loading="loading" border :data="blacklistList">
        <el-table-column label="姓名" align="center" prop="realName" />
        <el-table-column label="身份证号" align="center" prop="idCard" width="190" />
        <el-table-column label="关联访问员编号" align="center" prop="visitorId" width="170" />
        <el-table-column label="原因" align="center" prop="reason" show-overflow-tooltip />
        <el-table-column label="状态" align="center" width="100">
          <template #default="scope">
            <el-tag :type="statusMeta(BLACKLIST_STATUS, scope.row.status).type">{{ statusMeta(BLACKLIST_STATUS, scope.row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="拉黑时间" align="center" prop="createTime" width="180">
          <template #default="scope">
            <span>{{ proxy?.parseTime(scope.row.createTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="解除人" align="center" width="120">
          <template #default="scope">
            <span>{{ scope.row.releaseByName || scope.row.releaseBy }}</span>
          </template>
        </el-table-column>
        <el-table-column label="解除时间" align="center" prop="releaseTime" width="180">
          <template #default="scope">
            <span>{{ proxy?.parseTime(scope.row.releaseTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="解除原因" align="center" prop="releaseReason" show-overflow-tooltip />
        <el-table-column label="操作" width="100" align="center" class-name="small-padding fixed-width" fixed="right">
          <template #default="scope">
            <el-button v-if="scope.row.status === '0'" v-hasPermi="['gs:blacklist:remove']" link type="primary" @click="handleRelease(scope.row)">
              解除
            </el-button>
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

    <!-- 按身份证号拉黑 -->
    <el-dialog v-model="dialog.visible" :title="dialog.title" width="500px" append-to-body>
      <el-form ref="blacklistFormRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="身份证号" prop="idCard">
          <el-input v-model="form.idCard" maxlength="18" placeholder="请输入 18 位身份证号" />
        </el-form-item>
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

    <!-- 解除拉黑 -->
    <el-dialog v-model="releaseDialog.visible" title="解除拉黑" width="500px" append-to-body>
      <el-form ref="releaseFormRef" :model="releaseForm" :rules="releaseRules" label-width="80px">
        <el-form-item label="原因" prop="reason">
          <el-input v-model="releaseForm.reason" type="textarea" :rows="4" maxlength="500" show-word-limit placeholder="请输入解除原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" @click="submitRelease">确 定</el-button>
          <el-button @click="releaseDialog.visible = false">取 消</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsBlacklist" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { listBlacklist, addBlacklist, releaseBlacklist } from '@/api/gs/blacklist';
import { BlacklistForm, BlacklistQuery, BlacklistVO } from '@/api/gs/blacklist/types';
import { BLACKLIST_STATUS, isIdCard, reasonRule, statusMeta, toOptions } from '../visitor/status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const statusOptions = toOptions(BLACKLIST_STATUS);

const blacklistList = ref<BlacklistVO[]>([]);
const loading = ref(true);
const showSearch = ref(true);
const total = ref(0);
const blacklistFormRef = ref<ElFormInstance>();
const releaseFormRef = ref<ElFormInstance>();
const queryFormRef = ref<ElFormInstance>();

const dialog = reactive<DialogOption>({
  visible: false,
  title: ''
});
const releaseDialog = reactive<DialogOption>({
  visible: false,
  title: ''
});
const releaseTarget = ref<BlacklistVO>();
const releaseForm = reactive({ reason: '' });
const releaseRules = {
  reason: [reasonRule('解除原因不能为空')]
};

const initFormData: BlacklistForm = {
  idCard: '',
  realName: '',
  reason: ''
};

const data = reactive<PageData<BlacklistForm, BlacklistQuery>>({
  form: { ...initFormData },
  queryParams: {
    pageNum: 1,
    pageSize: 10,
    realName: '',
    status: ''
  },
  rules: {
    realName: [{ required: true, message: '姓名不能为空', trigger: 'blur' }],
    idCard: [
      { required: true, message: '身份证号不能为空', trigger: 'blur' },
      { validator: (_r: unknown, v: string, cb: (e?: Error) => void) => cb(isIdCard(v) ? undefined : new Error('身份证号格式不正确')), trigger: 'blur' }
    ],
    reason: [reasonRule('原因不能为空')]
  }
});

const { queryParams, form, rules } = toRefs<PageData<BlacklistForm, BlacklistQuery>>(data);

/** 查询黑名单列表 */
const getList = async () => {
  loading.value = true;
  try {
    const res = await listBlacklist(queryParams.value);
    blacklistList.value = res.rows;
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
  blacklistFormRef.value?.resetFields();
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

/** 按身份证号拉黑 */
const handleAdd = () => {
  reset();
  dialog.visible = true;
  dialog.title = '按身份证号拉黑';
};

/** 提交按钮 */
const submitForm = () => {
  blacklistFormRef.value?.validate(async (valid: boolean) => {
    if (valid) {
      await addBlacklist({ ...form.value, idCard: form.value.idCard?.toUpperCase(), realName: form.value.realName?.trim(), reason: form.value.reason.trim() });
      proxy?.$modal.msgSuccess('操作成功');
      dialog.visible = false;
      await getList();
    }
  });
};

/** 解除按钮操作 */
const handleRelease = (row: BlacklistVO) => {
  releaseTarget.value = row;
  releaseForm.reason = '';
  releaseFormRef.value?.resetFields();
  releaseDialog.visible = true;
};

/** 提交解除 */
const submitRelease = () => {
  releaseFormRef.value?.validate(async (valid: boolean) => {
    if (valid && releaseTarget.value) {
      await releaseBlacklist(releaseTarget.value.blacklistId, releaseForm.reason.trim());
      proxy?.$modal.msgSuccess('解除成功');
      releaseDialog.visible = false;
      await getList();
    }
  });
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
