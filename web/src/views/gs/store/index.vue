<template>
  <div class="app-container p-2">
    <PageHeader title="门店库" subtitle="维护品牌租户下的门店，支持 Excel 导入与导出" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
        <SurfaceCard v-show="showSearch" tier="lowest" class="filter-card">
          <el-form ref="queryFormRef" :model="queryParams" :inline="true">
            <el-form-item label="门店编码" prop="storeCode">
              <el-input v-model="queryParams.storeCode" placeholder="请输入门店编码" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="门店名称" prop="storeName">
              <el-input v-model="queryParams.storeName" placeholder="请输入门店名称" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="城市" prop="city">
              <el-input v-model="queryParams.city" placeholder="请输入城市" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="大区" prop="region">
              <el-input v-model="queryParams.region" placeholder="请输入大区" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="小区" prop="subRegion">
              <el-input v-model="queryParams.subRegion" placeholder="请输入小区" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="状态" prop="status">
              <el-select v-model="queryParams.status" placeholder="门店状态" clearable style="width: 160px">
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
              <el-button v-hasPermi="['gs:store:add']" type="primary" plain icon="Plus" @click="handleAdd">新增</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button v-hasPermi="['gs:store:remove']" type="danger" plain icon="Delete" :disabled="multiple" @click="handleDelete()">删除</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button v-hasPermi="['gs:store:import']" type="info" plain icon="Upload" @click="handleImport">导入</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button v-hasPermi="['gs:store:export']" type="warning" plain icon="Download" @click="handleExport">导出</el-button>
            </el-col>
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </el-row>
        </div>
        <el-table v-loading="loading" border :data="storeList" @selection-change="handleSelectionChange">
          <el-table-column type="selection" width="55" align="center" />
          <el-table-column label="门店编码" align="center" prop="storeCode" width="140" />
          <el-table-column label="门店名称" align="center" prop="storeName" show-overflow-tooltip />
          <el-table-column label="省份" align="center" prop="province" width="100" />
          <el-table-column label="城市" align="center" prop="city" width="100" />
          <el-table-column label="大区" align="center" prop="region" width="100" />
          <el-table-column label="小区" align="center" prop="subRegion" width="100" />
          <el-table-column label="地址" align="center" prop="address" show-overflow-tooltip />
          <el-table-column label="状态" align="center" width="90">
            <template #default="scope">
              <el-tag :type="statusMeta(STORE_STATUS, scope.row.status).type">{{ statusMeta(STORE_STATUS, scope.row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" align="center" prop="createTime" width="170">
            <template #default="scope">
              <span>{{ proxy?.parseTime(scope.row.createTime) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="220" align="center" class-name="small-padding fixed-width" fixed="right">
            <template #default="scope">
              <el-button v-hasPermi="['gs:store:edit']" link type="primary" icon="Edit" @click="handleUpdate(scope.row)">修改</el-button>
              <el-button v-hasPermi="['gs:store:edit']" link type="primary" @click="handleStatus(scope.row)">
                {{ scope.row.status === '0' ? '停用' : '启用' }}
              </el-button>
              <el-button v-hasPermi="['gs:store:remove']" link type="danger" icon="Delete" @click="handleDelete(scope.row)">删除</el-button>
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

    <StoreEditor v-model="dialog.visible" :title="dialog.title" :initial-store="editingStore" @saved="getList" />

    <!-- 导入对话框 -->
    <el-dialog v-model="upload.open" title="门店导入" width="420px" append-to-body>
      <el-upload
        ref="uploadRef"
        :limit="1"
        accept=".xlsx, .xls"
        :headers="upload.headers"
        :action="upload.url + '?updateSupport=' + upload.updateSupport"
        :disabled="upload.isUploading"
        :on-progress="handleFileUploadProgress"
        :on-success="handleFileSuccess"
        :on-error="handleFileError"
        :auto-upload="false"
        drag
      >
        <el-icon class="el-icon--upload">
          <i-ep-upload-filled />
        </el-icon>
        <div class="el-upload__text">将文件拖到此处，或<em>点击上传</em></div>
        <template #tip>
          <div class="text-center el-upload__tip">
            <div class="el-upload__tip">
              <el-checkbox v-model="upload.updateSupport" :true-value="1" :false-value="0" />覆盖已有编码
            </div>
            <span>仅允许导入 xls、xlsx 格式文件。</span>
            <el-link type="primary" :underline="false" style="font-size: 12px; vertical-align: baseline" @click="importTemplate">下载模板</el-link>
          </div>
        </template>
      </el-upload>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" :loading="upload.isUploading" @click="submitFileForm">确 定</el-button>
          <el-button @click="upload.open = false">取 消</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsStore" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import StoreEditor from './StoreEditor.vue';
import { listStore, getStore, delStore, changeStoreStatus, STORE_IMPORT_URL, STORE_IMPORT_TEMPLATE, STORE_EXPORT } from '@/api/gs/store';
import { StoreForm, StoreQuery, StoreVO } from '@/api/gs/store/types';
import { checkPermi } from '@/utils/permission';
import { globalHeaders } from '@/utils/request';
import { BRAND_TENANT_TIP, isDefaultTenant } from '../common/tenant';
import { STORE_STATUS, statusMeta, statusOptions } from './status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const defaultTenant = computed(() => isDefaultTenant());

const storeList = ref<StoreVO[]>([]);
const loading = ref(false);
const showSearch = ref(true);
const ids = ref<Array<number | string>>([]);
const multiple = ref(true);
const total = ref(0);
const queryFormRef = ref<ElFormInstance>();
const editingStore = ref<StoreForm>();
const uploadRef = ref<ElUploadInstance>();

const dialog = reactive<DialogOption>({
  visible: false,
  title: ''
});

/** 导入参数 */
const upload = reactive<ImportOption>({
  open: false,
  title: '',
  isUploading: false,
  updateSupport: 0,
  headers: globalHeaders(),
  url: import.meta.env.VITE_APP_BASE_API + STORE_IMPORT_URL
});

const queryParams = reactive<StoreQuery>({
  pageNum: 1,
  pageSize: 10,
  storeCode: '',
  storeName: '',
  city: '',
  region: '',
  subRegion: '',
  status: ''
});

/** 查询门店列表；默认租户下不发请求 */
const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listStore(queryParams);
    storeList.value = res.rows;
    total.value = res.total;
  } finally {
    loading.value = false;
  }
};

const handleQuery = () => {
  queryParams.pageNum = 1;
  getList();
};

const resetQuery = () => {
  queryFormRef.value?.resetFields();
  handleQuery();
};

const handleSelectionChange = (selection: StoreVO[]) => {
  ids.value = selection.map((item) => item.storeId);
  multiple.value = !selection.length;
};

const handleAdd = () => {
  editingStore.value = undefined;
  dialog.visible = true;
  dialog.title = '添加门店';
};

const handleUpdate = async (row: StoreVO) => {
  // 列表已包含全部表单字段。没有详情查询权时直接回填当前行。
  const store = checkPermi(['gs:store:query']) ? (await getStore(row.storeId)).data : row;
  editingStore.value = store;
  dialog.visible = true;
  dialog.title = '修改门店';
};

/** 启用或停用 */
const handleStatus = async (row: StoreVO) => {
  const text = row.status === '0' ? '停用' : '启用';
  await proxy?.$modal.confirm('确认要' + text + '门店"' + row.storeName + '"吗？');
  await changeStoreStatus(row.storeId, row.status === '0' ? '1' : '0');
  await getList();
  proxy?.$modal.msgSuccess(text + '成功');
};

/** 删除（行内单个，或勾选批量） */
const handleDelete = async (row?: StoreVO) => {
  const storeIds = row?.storeId || ids.value;
  await proxy?.$modal.confirm('是否确认删除选中的门店？');
  await delStore(storeIds);
  await getList();
  proxy?.$modal.msgSuccess('删除成功');
};

const handleImport = () => {
  upload.updateSupport = 0;
  upload.open = true;
};

const handleExport = () => {
  proxy?.download(STORE_EXPORT, { ...queryParams }, `store_${new Date().getTime()}.xlsx`);
};

const importTemplate = () => {
  proxy?.download(STORE_IMPORT_TEMPLATE, {}, `store_template_${new Date().getTime()}.xlsx`);
};

const handleFileUploadProgress = () => {
  upload.isUploading = true;
};

const escapeHtml = (text: string) => text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

/** 显示后端返回的导入结果（逐行错误按换行展示） */
const handleFileSuccess = (response: any, file: UploadFile) => {
  upload.open = false;
  upload.isUploading = false;
  uploadRef.value?.handleRemove(file);
  const msg = escapeHtml(String(response?.msg ?? '')).replace(/\n/g, '<br/>');
  ElMessageBox.alert("<div style='overflow: auto;overflow-x: hidden;max-height: 70vh;padding: 10px 20px 0;'>" + msg + '</div>', '导入结果', {
    dangerouslyUseHTMLString: true
  });
  getList();
};

const handleFileError = (_err: Error, file: UploadFile) => {
  upload.isUploading = false;
  uploadRef.value?.handleRemove(file);
  proxy?.$modal.msgError('导入失败');
};

const submitFileForm = () => {
  uploadRef.value?.submit();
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
