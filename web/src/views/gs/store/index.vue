<template>
  <div class="store-page">
    <PageHeader title="门店库">
      <template v-if="!defaultTenant" #actions>
        <el-button v-hasPermi="['gs:store:import']" icon="Upload" @click="handleImport">导入</el-button>
        <el-button v-hasPermi="['gs:store:export']" icon="Download" @click="handleExport">导出</el-button>
        <el-button v-hasPermi="['gs:store:add']" type="primary" icon="Plus" @click="handleAdd">新增门店</el-button>
      </template>
    </PageHeader>
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP" type="warning" show-icon :closable="false" />
    <template v-else>
      <SurfaceCard class="filter-card">
        <el-form :model="queryParams" class="store-filter" @submit.prevent="handleQuery">
          <div class="filter-row">
            <el-form-item label="门店编码" prop="storeCode">
              <el-input v-model="queryParams.storeCode" placeholder="请输入门店编码" clearable />
            </el-form-item>
            <el-form-item label="门店名称" prop="storeName">
              <el-input v-model="queryParams.storeName" placeholder="请输入门店名称" clearable />
            </el-form-item>
            <el-form-item label="城市" prop="city">
              <el-input v-model="queryParams.city" placeholder="请输入城市" clearable />
            </el-form-item>
            <div class="filter-actions">
              <el-button
                :type="showMoreFilters ? 'primary' : 'default'"
                :plain="showMoreFilters"
                :aria-expanded="showMoreFilters"
                aria-controls="store-more-filters"
                @click="showMoreFilters = !showMoreFilters"
              >
                更多筛选{{ appliedMoreCount ? '（' + appliedMoreCount + '）' : '' }}
                <el-icon><ArrowUp v-if="showMoreFilters" /><ArrowDown v-else /></el-icon>
              </el-button>
              <el-button icon="Search" native-type="submit">搜索</el-button>
              <el-button @click="resetQuery">重置</el-button>
              <el-button icon="Refresh" @click="getList">刷新</el-button>
            </div>
          </div>
          <div v-show="showMoreFilters" id="store-more-filters" class="filter-row more-filters">
            <el-form-item label="大区" prop="region">
              <el-input v-model="queryParams.region" placeholder="请输入大区" clearable />
            </el-form-item>
            <el-form-item label="小区" prop="subRegion">
              <el-input v-model="queryParams.subRegion" placeholder="请输入小区" clearable />
            </el-form-item>
            <el-form-item label="状态" prop="status">
              <el-select v-model="queryParams.status" placeholder="门店状态" clearable>
                <el-option v-for="opt in statusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
              </el-select>
            </el-form-item>
          </div>
        </el-form>
      </SurfaceCard>

      <SurfaceCard class="table-card">
        <div ref="tableContainer" class="table-content">
          <div class="table-toolbar">
            <div class="table-summary">
              <strong>门店列表</strong>
              <span>共 {{ total }} 家</span>
            </div>
            <div v-if="ids.length" class="selection-actions">
              <span>已选 {{ ids.length }} 家</span>
              <el-button link type="primary" @click="tableRef?.clearSelection()">清空选择</el-button>
              <el-button v-hasPermi="['gs:store:remove']" type="danger" plain icon="Delete" @click="handleDelete()">批量删除</el-button>
            </div>
          </div>
          <el-alert v-if="loadFailed" type="error" :closable="false" show-icon>
            <template #title>门店加载失败，请重试。<el-button link type="primary" @click="getList">重新加载</el-button></template>
          </el-alert>
          <el-table v-else ref="tableRef" v-loading="loading" :data="storeList" :empty-text="emptyText" @selection-change="handleSelectionChange">
            <el-table-column type="selection" :width="compactTable ? 36 : 44" align="center" />
            <el-table-column label="门店" :min-width="compactTable ? 100 : 160">
              <template #default="{ row }">
                <div class="cell-stack">
                  <strong class="cell-line" :title="row.storeName">{{ row.storeName || '—' }}</strong>
                  <span class="cell-line cell-meta" :title="row.storeCode">{{ row.storeCode || '—' }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="状态" :width="compactTable ? 68 : 88">
              <template #default="{ row }">
                <el-tag :type="statusMeta(STORE_STATUS, row.status).type">{{ statusMeta(STORE_STATUS, row.status).label }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column v-if="!compactTable" label="所属地区" min-width="140">
              <template #default="{ row }">
                <div class="cell-stack">
                  <span class="cell-line" :title="joinFields(row.province, row.city)">{{ joinFields(row.province, row.city) }}</span>
                  <span class="cell-line cell-meta" :title="joinFields(row.region, row.subRegion)">{{ joinFields(row.region, row.subRegion) }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column v-if="!compactTable" label="地址" min-width="180" prop="address" show-overflow-tooltip />
            <el-table-column label="操作" :width="compactTable ? 70 : 138" align="left" :fixed="compactTable ? false : 'right'">
              <template #default="{ row }">
                <div class="row-actions">
                  <el-button v-if="!compactTable" v-hasPermi="['gs:store:edit']" link type="primary" @click="handleUpdate(row)">修改</el-button>
                  <el-dropdown trigger="click">
                    <el-button link type="primary"
                      >更多<el-icon><ArrowDown /></el-icon
                    ></el-button>
                    <template #dropdown>
                      <el-dropdown-menu>
                        <el-dropdown-item v-if="compactTable && canEdit" @click="handleUpdate(row)">修改</el-dropdown-item>
                        <el-dropdown-item @click="detailStore = row">查看资料</el-dropdown-item>
                        <el-dropdown-item v-if="canEdit" @click="handleStatus(row)">{{ row.status === '0' ? '停用' : '启用' }}</el-dropdown-item>
                        <el-dropdown-item v-if="canRemove" divided @click="handleDelete(row)"
                          ><span class="danger-action">删除</span></el-dropdown-item
                        >
                      </el-dropdown-menu>
                    </template>
                  </el-dropdown>
                </div>
              </template>
            </el-table-column>
          </el-table>

          <div v-if="total > 0" class="table-pagination">
            <pagination
              v-model:page="queryParams.pageNum"
              v-model:limit="queryParams.pageSize"
              :total="total"
              :auto-scroll="false"
              @pagination="getList"
            />
          </div>
        </div>
      </SurfaceCard>
    </template>

    <StoreEditor v-model="dialog.visible" :title="dialog.title" :initial-store="editingStore" @saved="getList" />

    <el-dialog
      :model-value="!!detailStore"
      title="门店资料"
      width="min(560px, calc(100% - var(--space-4)))"
      append-to-body
      @update:model-value="detailStore = undefined"
    >
      <el-descriptions v-if="detailStore" :column="1" border>
        <el-descriptions-item label="门店名称">{{ detailStore.storeName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="门店编码">{{ detailStore.storeCode || '—' }}</el-descriptions-item>
        <el-descriptions-item label="省份">{{ detailStore.province || '—' }}</el-descriptions-item>
        <el-descriptions-item label="城市">{{ detailStore.city || '—' }}</el-descriptions-item>
        <el-descriptions-item label="大区">{{ detailStore.region || '—' }}</el-descriptions-item>
        <el-descriptions-item label="小区">{{ detailStore.subRegion || '—' }}</el-descriptions-item>
        <el-descriptions-item label="地址">{{ detailStore.address || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusMeta(STORE_STATUS, detailStore.status).label }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ proxy?.parseTime(detailStore.createTime) || '—' }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="detailStore = undefined">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 导入对话框 -->
    <el-dialog v-model="upload.open" title="门店导入" width="min(480px, calc(100% - var(--space-4)))" append-to-body>
      <div class="import-content">
        <div class="import-instructions">
          <div>
            <strong>按模板填写门店资料</strong>
            <div class="cell-meta">支持 .xls、.xlsx 文件</div>
          </div>
          <el-link type="primary" :underline="false" @click="importTemplate">下载模板</el-link>
        </div>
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
          <el-icon class="el-icon--upload"><i-ep-upload-filled /></el-icon>
          <div class="el-upload__text">将文件拖到此处，或<em>点击选择</em></div>
        </el-upload>
        <div class="import-options">
          <el-checkbox v-model="upload.updateSupport" :true-value="1" :false-value="0" :disabled="upload.isUploading">覆盖已有编码</el-checkbox>
          <div class="cell-meta">勾选后，同编码门店将按导入内容更新。</div>
        </div>
      </div>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="upload.open = false">取消</el-button>
          <el-button type="primary" :loading="upload.isUploading" @click="submitFileForm">开始导入</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsStore" lang="ts">
import { ArrowDown, ArrowUp } from '@element-plus/icons-vue';
import { useElementSize } from '@vueuse/core';
import type { TableInstance } from 'element-plus';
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
const loadFailed = ref(false);
const showMoreFilters = ref(false);
const ids = ref<Array<number | string>>([]);
const detailStore = ref<StoreVO>();
const canEdit = computed(() => checkPermi(['gs:store:edit']));
const canRemove = computed(() => checkPermi(['gs:store:remove']));
const total = ref(0);
const tableRef = ref<TableInstance>();
const tableContainer = ref<HTMLElement>();
const { width: tableWidth } = useElementSize(tableContainer);
// 对应下方完整表格的最小列宽之和，切换前避免操作列盖住门店。
const compactTable = computed(() => tableWidth.value > 0 && tableWidth.value < 750);
const editingStore = ref<StoreForm>();
const appliedMoreCount = ref(0);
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

const currentFilters = () => ({
  storeCode: queryParams.storeCode,
  storeName: queryParams.storeName,
  city: queryParams.city,
  region: queryParams.region,
  subRegion: queryParams.subRegion,
  status: queryParams.status
});
const appliedFilters = ref(currentFilters());
const emptyText = computed(() => (Object.values(appliedFilters.value).some(Boolean) ? '暂无符合条件的门店' : '暂无门店'));

/** 查询门店列表；默认租户下不发请求 */
const getList = async () => {
  if (defaultTenant.value) return;
  loadFailed.value = false;
  loading.value = true;
  const request = { ...queryParams, ...appliedFilters.value };
  try {
    const res = await listStore(request);
    storeList.value = res.rows;
    appliedMoreCount.value = [request.region, request.subRegion, request.status].filter(Boolean).length;
    total.value = res.total;
  } catch {
    loadFailed.value = true;
    storeList.value = [];
    ids.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
};

const handleQuery = () => {
  appliedFilters.value = currentFilters();
  queryParams.pageNum = 1;
  getList();
};

const resetQuery = () => {
  Object.assign(queryParams, { storeCode: '', storeName: '', city: '', region: '', subRegion: '', status: '' });
  handleQuery();
};

const handleSelectionChange = (selection: StoreVO[]) => {
  ids.value = selection.map((item) => item.storeId);
};

const joinFields = (...fields: string[]) => fields.filter(Boolean).join(' / ') || '—';

const handleAdd = () => {
  editingStore.value = undefined;
  dialog.visible = true;
  dialog.title = '新增门店';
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
  if (!row && !ids.value.length) return;
  const target = row ? '门店「' + row.storeName + '」（' + row.storeCode + '）' : '选中的 ' + ids.value.length + ' 家门店';
  await proxy?.$modal.confirm('是否确认删除' + target + '？');
  await delStore(storeIds);
  await getList();
  proxy?.$modal.msgSuccess('删除成功');
};

const handleImport = () => {
  upload.updateSupport = 0;
  upload.open = true;
};

const handleExport = () => {
  proxy?.download(STORE_EXPORT, { ...queryParams, ...appliedFilters.value }, `store_${new Date().getTime()}.xlsx`);
};

const importTemplate = () => {
  proxy?.download(STORE_IMPORT_TEMPLATE, {}, `store_template_${new Date().getTime()}.xlsx`);
};

const handleFileUploadProgress = () => {
  upload.isUploading = true;
};

/** 显示后端返回的导入结果（逐行错误按换行展示） */
const handleFileSuccess = (response: any, file: UploadFile) => {
  upload.open = false;
  upload.isUploading = false;
  uploadRef.value?.handleRemove(file);
  ElMessageBox.alert(String(response?.msg ?? ''), '导入结果', { customClass: 'store-import-result' });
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
.store-page :deep(.page-header) {
  margin-bottom: var(--space-3);
}
.store-page :deep(.page-header h1) {
  font-size: var(--fs-page-title);
  line-height: var(--lh-page-title);
}
.store-page :deep(.surface-card) {
  padding: var(--space-4);
}
.store-page {
  min-width: 0;
}
.filter-card {
  margin-bottom: var(--space-3);
  container-type: inline-size;
}
.store-filter {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 280px)) minmax(max-content, 1fr);
  column-gap: var(--space-3);
}
.filter-row {
  grid-column: 1 / -1;
  display: grid;
  grid-template-columns: subgrid;
  align-items: center;
  gap: var(--space-2) var(--space-3);
}
.filter-row :deep(.el-form-item) {
  min-width: 0;
  margin: 0;
}
.filter-row :deep(.el-form-item__label) {
  min-width: 5em;
}
.filter-row :deep(.el-select) {
  width: 100%;
}
.filter-actions,
.row-actions,
.selection-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
}
.filter-actions :deep(.el-button + .el-button),
.row-actions :deep(.el-button + .el-button),
.selection-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}
.filter-actions {
  margin-inline-start: auto;
}
.more-filters {
  margin-top: var(--space-3);
  padding-top: var(--space-3);
  border-top: 1px solid var(--el-border-color-lighter);
}
.table-card {
  min-width: 0;
}
.table-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-bottom: var(--space-3);
}
.table-summary {
  display: flex;
  align-items: baseline;
  gap: var(--space-2);
  color: var(--text-secondary);
}
.table-summary strong {
  color: var(--text-primary);
}
.selection-actions {
  color: var(--color-primary);
}
.cell-stack {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}
.cell-stack strong {
  color: var(--text-primary);
  font-weight: 600;
}
.cell-line {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.cell-meta {
  color: var(--text-muted);
  font-size: var(--fs-meta);
  line-height: var(--lh-meta);
}
.table-card :deep(.el-table) {
  --el-table-header-bg-color: var(--surface-container-low);
}
.table-card :deep(.el-table__cell) {
  padding-block: var(--space-1);
}
.row-actions {
  flex-wrap: nowrap;
}
.danger-action {
  color: var(--status-danger);
}
.table-pagination {
  margin-top: var(--space-3);
  overflow-x: auto;
}
.import-content {
  display: grid;
  gap: var(--space-4);
}
.import-instructions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.import-options {
  display: grid;
  gap: var(--space-1);
}
@media (max-height: 450px) {
  .table-toolbar:not(:has(.selection-actions)) {
    display: none;
  }
}
/* 三个带标签的输入框和一组操作按钮放不下时，先将操作移到下一行。 */
@container (max-width: 960px) {
  .store-filter {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .filter-actions {
    grid-column: 1 / -1;
  }
}
@container (max-width: 599px) {
  .store-filter {
    grid-template-columns: minmax(0, 1fr);
  }
}
@media (max-width: 600px) {
  .cell-line {
    white-space: normal;
    overflow-wrap: anywhere;
  }
  .store-page :deep(.page-header) {
    gap: var(--space-2);
  }
  .filter-actions {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    width: 100%;
    margin-inline-start: 0;
  }
  .table-pagination :deep(.el-pagination) {
    float: none;
  }
}
</style>

<style>
.store-import-result .el-message-box__message {
  max-height: 70vh;
  overflow: auto;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
