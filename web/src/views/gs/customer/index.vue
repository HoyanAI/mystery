<template>
  <div class="list-page">
    <PageHeader v-if="defaultTenant" title="客户账号" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
        <SurfaceCard v-show="showSearch" class="filter-card">
          <el-form ref="queryFormRef" :model="queryParams" :inline="true">
            <el-form-item label="用户名" prop="userName">
              <el-input v-model="queryParams.userName" placeholder="请输入用户名" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="昵称" prop="nickName">
              <el-input v-model="queryParams.nickName" placeholder="请输入昵称" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="手机号" prop="phonenumber">
              <el-input v-model="queryParams.phonenumber" placeholder="请输入手机号" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <ListFilterActions :values="[queryParams.status]" :loading="loading">
              <el-button icon="Search" @click="handleQuery">搜索</el-button>
              <el-button @click="resetQuery">重置</el-button>
              <template #more>
                <el-form-item label="状态" prop="status">
                  <el-select v-model="queryParams.status" placeholder="账号状态" clearable>
                    <el-option v-for="opt in statusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
                  </el-select>
                </el-form-item>
              </template>
            </ListFilterActions>
          </el-form>
        </SurfaceCard>
      </transition>

      <SurfaceCard class="table-card">
        <PageHeader title="客户账号" :total="total">
          <template #actions>
            <el-button v-hasPermi="['gs:customer:add']" type="primary" icon="Plus" @click="handleAdd">新增</el-button>
            <el-button v-hasPermi="['gs:customer:auth']" icon="Shop" :disabled="multiple" @click="handleAuthorize()"> 批量授权 </el-button>
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </template>
        </PageHeader>
        <el-table v-loading="loading" border :data="customerList" @selection-change="handleSelectionChange">
          <el-table-column type="selection" width="55" align="center" />
          <el-table-column label="账号" min-width="150">
            <template #default="{ row }">
              <div>{{ row.nickName || '-' }}</div>
              <div class="secondary-text">{{ row.userName }}</div>
            </template>
          </el-table-column>
          <el-table-column label="账号类型" align="center" width="100">
            <template #default="scope">{{ ACCOUNT_KIND[scope.row.accountKind] || scope.row.accountKind }}</template>
          </el-table-column>
          <el-table-column label="联系方式" min-width="155">
            <template #default="{ row }">
              <div>{{ row.phonenumber || '-' }}</div>
              <div class="secondary-text break-text">{{ row.email || '-' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="功能权限" min-width="135">
            <template #default="{ row }">
              <div>听录音：{{ flagText(row.audioAllowed) }}</div>
              <div>看附件：{{ flagText(row.attachmentAllowed) }}</div>
              <div>可申诉：{{ flagText(row.appealAllowed) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="已授权门店数" align="center" prop="storeCount" width="120" />
          <el-table-column label="状态" align="center" width="90">
            <template #default="scope">
              <el-tag :type="statusMeta(CUSTOMER_STATUS, scope.row.status).type">{{ statusMeta(CUSTOMER_STATUS, scope.row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" align="center" prop="createTime" width="170">
            <template #default="scope">
              <span>{{ proxy?.parseTime(scope.row.createTime) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="230" align="center" class-name="small-padding fixed-width" fixed="right">
            <template #default="scope">
              <div class="row-actions">
                <el-button v-hasPermi="['gs:customer:edit']" link type="primary" icon="Edit" @click="handleUpdate(scope.row)">修改</el-button>
                <el-button v-hasPermi="['gs:customer:auth']" link type="primary" icon="Shop" @click="handleAuthorize(scope.row)">门店授权</el-button>
                <el-dropdown v-hasPermi="['gs:customer:resetPwd', 'gs:customer:edit']" trigger="click">
                  <el-button link type="primary">更多<el-icon><ArrowDown /></el-icon></el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item v-hasPermi="['gs:customer:resetPwd']" @click="handleResetPwd(scope.row)">重置密码</el-dropdown-item>
                      <el-dropdown-item v-hasPermi="['gs:customer:edit']" @click="handleStatus(scope.row)">
                        {{ scope.row.status === '0' ? '停用' : '启用' }}
                      </el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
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

    <!-- 新增修改对话框 -->
    <el-dialog v-model="dialog.visible" :title="dialog.title" width="520px" append-to-body>
      <el-form ref="customerFormRef" :model="form" :rules="rules" label-width="90px">
        <el-divider content-position="left">基本信息</el-divider>
        <el-form-item label="用户名" prop="userName">
          <el-input v-model="form.userName" :disabled="!!form.userId" maxlength="30" placeholder="请输入用户名" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickName">
          <el-input v-model="form.nickName" maxlength="30" placeholder="请输入昵称" />
        </el-form-item>
        <el-form-item v-if="!form.userId" label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password maxlength="20" placeholder="请输入密码" />
        </el-form-item>
        <el-form-item label="手机号" prop="phonenumber">
          <el-input v-model="form.phonenumber" maxlength="11" placeholder="请输入手机号" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" maxlength="50" placeholder="请输入邮箱" />
        </el-form-item>
        <el-form-item label="账号类型" prop="accountKind">
          <el-radio-group v-model="form.accountKind">
            <el-radio v-for="(label, value) in ACCOUNT_KIND" :key="value" :value="value">{{ label }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-divider content-position="left">功能权限</el-divider>
        <el-form-item label="听录音" prop="audioAllowed">
          <el-switch v-model="form.audioAllowed" active-value="1" inactive-value="0" />
        </el-form-item>
        <el-form-item label="看附件" prop="attachmentAllowed">
          <el-switch v-model="form.attachmentAllowed" active-value="1" inactive-value="0" />
        </el-form-item>
        <el-form-item label="可申诉" prop="appealAllowed">
          <el-switch v-model="form.appealAllowed" active-value="1" inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="cancel">取 消</el-button>
          <el-button type="primary" @click="submitForm">确 定</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 门店授权对话框 -->
    <el-dialog v-model="auth.visible" title="门店授权" width="min(1060px, 96vw)" append-to-body @closed="resetAuth">
      <div class="authorization-layout">
        <section class="authorization-candidates">
          <h3>候选门店</h3>
          <el-form :model="storeQuery" class="store-filters">
            <el-form-item label="门店编码">
              <el-input v-model="storeQuery.storeCode" placeholder="门店编码" clearable @keyup.enter="searchStores" />
            </el-form-item>
            <el-form-item label="门店名称">
              <el-input v-model="storeQuery.storeName" placeholder="门店名称" clearable @keyup.enter="searchStores" />
            </el-form-item>
            <el-form-item label="城市">
              <el-input v-model="storeQuery.city" placeholder="城市" clearable @keyup.enter="searchStores" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" icon="Search" @click="searchStores">搜索</el-button>
            </el-form-item>
          </el-form>
          <el-table
            ref="storeTableRef"
            v-loading="auth.loading"
            border
            height="300"
            :data="storeList"
            row-key="storeId"
            @select="handleStoreSelect"
            @select-all="handleStoreSelectAll"
          >
            <el-table-column type="selection" width="55" align="center" />
            <el-table-column label="门店" min-width="140">
              <template #default="{ row }">
                <div>{{ row.storeName }}</div>
                <div class="secondary-text">{{ row.storeCode }}</div>
              </template>
            </el-table-column>
            <el-table-column label="城市" prop="city" width="100" />
            <el-table-column label="大区" prop="region" width="100" />
            <el-table-column label="小区" prop="subRegion" width="100" />
          </el-table>
          <pagination
            v-show="storeTotal > 0"
            v-model:page="storeQuery.pageNum"
            v-model:limit="storeQuery.pageSize"
            :total="storeTotal"
            :auto-scroll="false"
            :pager-count="5"
            @pagination="loadStores"
          />
        </section>
        <section class="authorization-summary">
          <h3>授权对象</h3>
          <div class="break-text">{{ auth.userNames.join('、') }}（共 {{ auth.userIds.length }} 个）</div>
          <el-form label-position="top">
            <el-form-item label="授权方式">
              <el-radio-group v-model="auth.mode">
                <el-radio v-for="(label, value) in AUTH_MODE" :key="value" :value="value">{{ label }}</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-form>
          <el-alert :title="AUTH_MODE_DESCRIPTION[auth.mode]" :type="auth.mode === 'replace' ? 'warning' : 'info'" :closable="false" show-icon />
          <h3>已选门店 {{ auth.storeIds.size }} 个</h3>
          <div v-if="auth.storeIds.size === 0" class="secondary-text">尚未选择门店</div>
          <ul v-else class="selected-store-list">
            <li v-for="storeId in auth.storeIds" :key="storeId" class="selected-store">
              <div class="break-text">
                <div>{{ selectedStoreInfo.get(storeId)?.storeName || `门店 ID：${storeId}` }}</div>
                <div class="secondary-text">{{ selectedStoreInfo.get(storeId)?.storeCode || '尚未取得门店名称' }}</div>
              </div>
              <el-button link type="primary" @click="removeSelectedStore(storeId)">移除</el-button>
            </li>
          </ul>
        </section>
      </div>
      <template #footer>
        <span class="mr-2">已选门店 {{ auth.storeIds.size }} 个</span>
        <el-button @click="auth.visible = false">取 消</el-button>
        <el-button type="primary" :loading="auth.submitting" :disabled="auth.loading" @click="submitAuthorize">确 定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsCustomer" lang="ts">
import { ArrowDown } from '@element-plus/icons-vue';
import ListFilterActions from '@/components/common/ListFilterActions.vue';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import {
  listCustomer,
  getCustomer,
  addCustomer,
  updateCustomer,
  changeCustomerStatus,
  resetCustomerPwd,
  getCustomerStoreIds,
  listCustomerStoreOptions,
  authorizeStores
} from '@/api/gs/customer';
import { AuthorizeMode, CustomerForm, CustomerQuery, CustomerVO, StoreOption, StoreOptionQuery } from '@/api/gs/customer/types';
import { to } from 'await-to-js';
import { BRAND_TENANT_TIP, isDefaultTenant } from '../common/tenant';
import { ACCOUNT_KIND, AUTH_MODE, CUSTOMER_STATUS, flagText, statusMeta, statusOptions } from './status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const defaultTenant = computed(() => isDefaultTenant());

const customerList = ref<CustomerVO[]>([]);
const loading = ref(false);
const showSearch = ref(true);
const selected = ref<CustomerVO[]>([]);
const multiple = ref(true);
const total = ref(0);
const queryFormRef = ref<ElFormInstance>();
const customerFormRef = ref<ElFormInstance>();

const dialog = reactive<DialogOption>({
  visible: false,
  title: ''
});

const initFormData: CustomerForm = {
  userId: undefined,
  userName: '',
  nickName: '',
  password: '',
  phonenumber: '',
  email: '',
  accountKind: 'sub',
  audioAllowed: '0',
  attachmentAllowed: '1',
  appealAllowed: '1'
};

const data = reactive<PageData<CustomerForm, CustomerQuery>>({
  form: { ...initFormData },
  queryParams: {
    pageNum: 1,
    pageSize: 10,
    userName: '',
    nickName: '',
    phonenumber: '',
    status: ''
  },
  rules: {
    userName: [
      { required: true, message: '用户名不能为空', trigger: 'blur' },
      { min: 2, max: 20, message: '用户名长度必须介于 2 和 20 之间', trigger: 'blur' }
    ],
    nickName: [{ required: true, message: '昵称不能为空', trigger: 'blur' }],
    password: [
      { required: true, message: '密码不能为空', trigger: 'blur' },
      { min: 5, max: 20, message: '密码长度必须介于 5 和 20 之间', trigger: 'blur' },
      { pattern: /^[^<>"'|\\]+$/, message: '不能包含非法字符：< > " \' \\ |', trigger: 'blur' }
    ],
    phonenumber: [{ pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号码', trigger: 'blur' }],
    email: [{ type: 'email', message: '请输入正确的邮箱地址', trigger: ['blur', 'change'] }],
    accountKind: [{ required: true, message: '请选择账号类型', trigger: 'change' }]
  }
});

const { queryParams, form, rules } = toRefs<PageData<CustomerForm, CustomerQuery>>(data);

/** 查询客户账号列表；默认租户下不发请求 */
const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listCustomer(queryParams.value);
    customerList.value = res.rows;
    total.value = res.total;
  } finally {
    loading.value = false;
  }
};

const cancel = () => {
  reset();
  dialog.visible = false;
};

const reset = () => {
  form.value = { ...initFormData };
  customerFormRef.value?.resetFields();
};

const handleQuery = () => {
  queryParams.value.pageNum = 1;
  getList();
};

const resetQuery = () => {
  queryFormRef.value?.resetFields();
  handleQuery();
};

const handleSelectionChange = (selection: CustomerVO[]) => {
  selected.value = selection;
  multiple.value = !selection.length;
};

const handleAdd = () => {
  reset();
  dialog.visible = true;
  dialog.title = '添加客户账号';
};

const handleUpdate = async (row: CustomerVO) => {
  reset();
  const res = await getCustomer(row.userId);
  Object.assign(form.value, res.data, { password: '' });
  dialog.visible = true;
  dialog.title = '修改客户账号';
};

const submitForm = () => {
  customerFormRef.value?.validate(async (valid: boolean) => {
    if (valid) {
      if (form.value.userId) {
        await updateCustomer(form.value);
      } else {
        await addCustomer(form.value);
      }
      proxy?.$modal.msgSuccess('操作成功');
      dialog.visible = false;
      await getList();
    }
  });
};

/** 启用或停用 */
const handleStatus = async (row: CustomerVO) => {
  const text = row.status === '0' ? '停用' : '启用';
  await proxy?.$modal.confirm('确认要' + text + '账号"' + row.userName + '"吗？');
  await changeCustomerStatus(row.userId, row.status === '0' ? '1' : '0');
  await getList();
  proxy?.$modal.msgSuccess(text + '成功');
};

/** 重置密码 */
const handleResetPwd = async (row: CustomerVO) => {
  const [err, res] = await to(
    ElMessageBox.prompt(`请输入"${row.userName}"的新密码`, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      closeOnClickModal: false,
      inputType: 'password',
      inputPattern: /^.{5,20}$/,
      inputErrorMessage: '用户密码长度必须介于 5 和 20 之间',
      inputValidator: (value) => (/<|>|"|'|\||\\/.test(value) ? '不能包含非法字符：< > " \' \\ |' : true)
    })
  );
  if (!err && res) {
    await resetCustomerPwd(row.userId, res.value);
    proxy?.$modal.msgSuccess('修改成功');
  }
};

// ---------------- 门店授权 ----------------
const storeTableRef = ref<ElTableInstance>();
const storeList = ref<StoreOption[]>([]);
const storeTotal = ref(0);
const storeQuery = reactive<StoreOptionQuery>({ pageNum: 1, pageSize: 10, storeCode: '', storeName: '', city: '' });
const selectedStoreInfo = reactive(new Map<number | string, StoreOption>());
let authorizationSession = 0;
const AUTH_MODE_DESCRIPTION: Record<AuthorizeMode, string> = {
  add: '为所选账号增加这些门店，保留原有授权。',
  remove: '从所选账号的现有授权中移除这些门店。',
  replace: '所选账号仅保留本次选中的门店，其余原有授权将被移除。'
};

const auth = reactive({
  visible: false,
  loading: false,
  submitting: false,
  mode: 'add' as AuthorizeMode,
  userIds: [] as Array<number | string>,
  userNames: [] as string[],
  /** 跨页保留的已选门店编号 */
  storeIds: new Set<number | string>()
});

/** 加载当前页门店，并恢复本页已选状态 */
const loadStores = async () => {
  const session = authorizationSession;
  auth.loading = true;
  try {
    const res = await listCustomerStoreOptions(storeQuery);
    if (!auth.visible || session !== authorizationSession) return;
    storeList.value = res.rows;
    storeTotal.value = res.total;
    await nextTick();
    if (!auth.visible || session !== authorizationSession) return;
    storeList.value.forEach((s) => {
      selectedStoreInfo.set(s.storeId, s);
      storeTableRef.value?.toggleRowSelection(s, auth.storeIds.has(s.storeId));
    });
  } finally {
    if (session === authorizationSession) auth.loading = false;
  }
};

const searchStores = () => {
  storeQuery.pageNum = 1;
  loadStores();
};

const handleStoreSelect = (selection: StoreOption[], row: StoreOption) => {
  if (selection.some((item) => item.storeId === row.storeId)) auth.storeIds.add(row.storeId);
  else auth.storeIds.delete(row.storeId);
};

const handleStoreSelectAll = (selection: StoreOption[]) => {
  const checked = new Set(selection.map((item) => item.storeId));
  storeList.value.forEach((s) => (checked.has(s.storeId) ? auth.storeIds.add(s.storeId) : auth.storeIds.delete(s.storeId)));
};

const removeSelectedStore = (storeId: number | string) => {
  auth.storeIds.delete(storeId);
  const row = storeList.value.find((item) => item.storeId === storeId);
  if (row) storeTableRef.value?.toggleRowSelection(row, false);
};

/** 只在单户初始回填尚有未知名称时，依次补查授权候选，不影响左侧分页。 */
const loadMissingStoreInfo = async (session: number) => {
  const active = () => auth.visible && session === authorizationSession;
  const missing = () => [...auth.storeIds].some((id) => !selectedStoreInfo.has(id));
  if (!missing() || storeTotal.value <= storeList.value.length) return;
  const pageSize = 100;
  try {
    for (let pageNum = 1; active() && missing(); pageNum++) {
      const res = await listCustomerStoreOptions({ pageNum, pageSize, storeCode: '', storeName: '', city: '' });
      if (!active()) return;
      res.rows.forEach((store) => {
        if (auth.storeIds.has(store.storeId)) selectedStoreInfo.set(store.storeId, store);
      });
      if (!res.rows.length || pageNum * pageSize >= res.total) return;
    }
  } catch {
    // 候选查询失败时保留所有原授权编号，仍可以核对或移除。
  }
};

/** 单个账号（行内）或勾选的多个账号 */
const handleAuthorize = async (row?: CustomerVO) => {
  const rows = row ? [row] : selected.value;
  if (!rows.length) return;
  const session = ++authorizationSession;
  auth.userIds = rows.map((r) => r.userId);
  auth.userNames = rows.map((r) => r.userName);
  auth.mode = 'add';
  auth.storeIds = new Set();
  selectedStoreInfo.clear();
  // 单个账号且选择覆盖时，用已授权门店作为初始勾选更直观
  if (rows.length === 1) {
    const res = await getCustomerStoreIds(rows[0].userId);
    if (session !== authorizationSession) return;
    auth.storeIds = new Set(res.data);
    auth.mode = 'replace';
  }
  Object.assign(storeQuery, { pageNum: 1, storeCode: '', storeName: '', city: '' });
  auth.visible = true;
  await loadStores();
  if (rows.length === 1) void loadMissingStoreInfo(session);
};

const resetAuth = () => {
  authorizationSession++;
  auth.loading = false;
  auth.storeIds = new Set();
  selectedStoreInfo.clear();
  storeList.value = [];
  storeTableRef.value?.clearSelection();
};

const submitAuthorize = async () => {
  if (auth.loading || auth.submitting) return;
  if (auth.mode !== 'replace' && auth.storeIds.size === 0) {
    proxy?.$modal.msgWarning('请选择门店');
    return;
  }
  if (auth.mode === 'replace' && auth.storeIds.size === 0) {
    await proxy?.$modal.confirm('未选择门店，覆盖将清空所选账号的全部授权，是否继续？');
  }
  auth.submitting = true;
  try {
    await authorizeStores({ userIds: auth.userIds, storeIds: [...auth.storeIds], mode: auth.mode });
    proxy?.$modal.msgSuccess('授权成功');
    auth.visible = false;
    await getList();
  } finally {
    auth.submitting = false;
  }
};

onMounted(() => {
  getList();
});
</script>

<style scoped>
.row-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: var(--space-2);
}
.row-actions :deep(.el-button + .el-button) {
  margin-inline-start: 0;
}
.secondary-text {
  color: var(--text-muted);
  font-size: var(--el-font-size-small);
}
.break-text {
  overflow-wrap: anywhere;
}
.authorization-layout {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr);
  gap: var(--space-4);
}
.authorization-candidates,
.authorization-summary {
  min-width: 0;
}
.authorization-candidates :deep(.el-pagination) {
  float: none;
  flex-wrap: wrap;
  row-gap: var(--space-2);
}
.store-filters {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: var(--space-3);
}
.store-filters :deep(.el-form-item) {
  min-width: 0;
}
.authorization-summary {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  border-left: 1px solid var(--el-border-color-lighter);
  padding-left: var(--space-4);
}
.authorization-layout h3 {
  margin: 0 0 var(--space-2);
  font-size: var(--el-font-size-base);
  font-weight: 600;
  color: var(--text-primary);
}
.authorization-summary :deep(.el-form-item) {
  margin-bottom: 0;
}
.selected-store-list {
  max-height: 240px;
  overflow-y: auto;
  margin: 0;
  padding: 0;
  list-style: none;
}
.selected-store {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-2) 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
@media (max-width: 767px) {
  .store-filters {
    grid-template-columns: minmax(0, 1fr);
  }
  .authorization-layout {
    grid-template-columns: minmax(0, 1fr);
  }
  .authorization-summary {
    border-left: 0;
    border-top: 1px solid var(--el-border-color-lighter);
    padding: var(--space-4) 0 0;
  }
}
</style>
