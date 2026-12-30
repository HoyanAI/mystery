<template>
  <div :class="projectId ? 'project-detail-page' : 'list-page'">
    <PageHeader v-if="defaultTenant" title="项目" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_QUESTIONNAIRE" type="warning" show-icon :closable="false" class="mb-2" />
    <ProjectWorkspace v-else-if="projectId" :key="projectId" :project-id="projectId" @back="router.push({ path: projectPath })" />
    <template v-else>
      <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
        <SurfaceCard v-show="showSearch" class="filter-card">
          <el-form :model="queryParams" :inline="true">
            <el-form-item label="项目名称" prop="projectName">
              <el-input v-model="queryParams.projectName" placeholder="请输入项目名称" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="状态" prop="status">
              <el-select v-model="queryParams.status" placeholder="项目状态" clearable style="width: 160px">
                <el-option v-for="opt in projectStatusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
              <el-button @click="resetQuery">重置</el-button>
            </el-form-item>
          </el-form>
        </SurfaceCard>
      </transition>

      <SurfaceCard class="table-card">
        <div ref="tableContainer" class="project-table">
          <PageHeader title="项目" :total="total" unit="个">
            <template #actions>
              <template v-if="ids.length && canRemove">
                <span class="selection-count">已选 {{ ids.length }} 个</span>
                <el-button type="danger" plain icon="Delete" @click="handleDelete()">批量删除</el-button>
              </template>
              <el-button v-hasPermi="['gs:project:add']" type="primary" icon="Plus" @click="handleAdd">新增项目</el-button>
              <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
            </template>
          </PageHeader>
          <el-table v-loading="loading" :data="projectList" row-key="projectId" @selection-change="handleSelectionChange">
            <el-table-column type="selection" :width="compactTable ? 36 : 44" align="center" />
            <el-table-column label="项目名称" :min-width="compactTable ? 120 : 240">
              <template #default="{ row }">
                <div class="project-cell">
                  <button type="button" class="project-name" @click="enter(row)">{{ row.projectName }}</button>
                  <span class="project-meta">创建于 {{ proxy?.parseTime(row.createTime, '{y}-{m}-{d}') || '—' }}</span>
                  <template v-if="compactTable">
                    <div class="project-compact-meta">
                      <el-tag size="small" :type="statusMeta(PROJECT_STATUS, row.status).type">{{
                        statusMeta(PROJECT_STATUS, row.status).label
                      }}</el-tag>
                      <span class="project-meta">执行中 {{ row.runningRoundCount == null ? '—' : row.runningRoundCount + ' 轮' }}</span>
                    </div>
                    <div v-if="row.taskCount != null && row.releasedTaskCount != null && Number(row.taskCount) > 0" class="project-progress-cell">
                      <span class="project-meta">已放行 {{ row.releasedTaskCount }}/{{ row.taskCount }} · {{ progressPercent(row) }}%</span>
                      <el-progress :percentage="progressPercent(row)" :show-text="false" />
                    </div>
                    <span v-else class="project-meta">{{ row.taskCount == null || row.releasedTaskCount == null ? '任务进度 —' : '暂无任务' }}</span>
                  </template>
                </div>
              </template>
            </el-table-column>
            <el-table-column v-if="!compactTable" label="项目状态" width="112">
              <template #default="{ row }">
                <el-tag :type="statusMeta(PROJECT_STATUS, row.status).type">{{ statusMeta(PROJECT_STATUS, row.status).label }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column v-if="!compactTable" label="执行中轮次" min-width="132">
              <template #default="{ row }">
                <span v-if="row.runningRoundCount != null"
                  ><strong class="metric-value">{{ row.runningRoundCount }}</strong> 轮</span
                >
                <span v-else class="project-meta">—</span>
              </template>
            </el-table-column>
            <el-table-column v-if="!compactTable" label="已放行进度" min-width="220">
              <template #default="{ row }">
                <div v-if="row.taskCount != null && row.releasedTaskCount != null && Number(row.taskCount) > 0" class="project-progress-cell">
                  <div class="progress-values">
                    <span
                      ><strong class="metric-value">{{ row.releasedTaskCount }}</strong> / {{ row.taskCount }} 项</span
                    ><strong>{{ progressPercent(row) }}%</strong>
                  </div>
                  <el-progress :percentage="progressPercent(row)" :show-text="false" />
                </div>
                <span v-else class="project-meta">{{ row.taskCount == null || row.releasedTaskCount == null ? '—' : '暂无任务' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" :width="compactTable ? 74 : 166" :fixed="compactTable ? false : 'right'">
              <template #default="{ row }">
                <div class="project-row-actions">
                  <el-button v-if="!compactTable" link type="primary" @click="enter(row)">进入项目</el-button>
                  <el-dropdown trigger="click">
                    <el-button link type="primary"
                      >更多<el-icon><ArrowDown /></el-icon
                    ></el-button>
                    <template #dropdown>
                      <el-dropdown-menu>
                        <el-dropdown-item v-if="compactTable" @click="enter(row)">进入项目</el-dropdown-item>
                        <el-dropdown-item @click="detailProject = row">查看资料</el-dropdown-item>
                        <el-dropdown-item v-if="canEdit" @click="handleUpdate(row)">修改</el-dropdown-item>
                        <el-dropdown-item v-if="canEdit" @click="handleStatus(row)">{{ row.status === '0' ? '归档' : '恢复' }}</el-dropdown-item>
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

          <div class="table-pagination">
            <pagination
              v-show="total > 0"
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

    <!-- 新增修改对话框 -->
    <el-dialog v-model="dialog.visible" :title="dialog.title" width="min(560px, calc(100% - var(--space-4)))" append-to-body>
      <el-form ref="projectFormRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="项目名称" prop="projectName">
          <el-input v-model="form.projectName" maxlength="100" placeholder="请输入项目名称" />
        </el-form-item>
        <el-form-item label="合同信息" prop="contractInfo">
          <el-input v-model="form.contractInfo" type="textarea" maxlength="500" placeholder="请输入合同信息" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio v-for="opt in projectStatusOptions" :key="opt.value" :value="opt.value">{{ opt.label }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" maxlength="500" placeholder="请输入备注" />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="cancel">取 消</el-button>
          <el-button type="primary" @click="submitForm">确 定</el-button>
        </div>
      </template>
    </el-dialog>
    <el-dialog
      :model-value="!!detailProject"
      title="项目资料"
      width="min(560px, calc(100% - var(--space-4)))"
      append-to-body
      @update:model-value="
        (visible) => {
          if (!visible) detailProject = undefined;
        }
      "
    >
      <el-descriptions v-if="detailProject" :column="1" border class="project-description">
        <el-descriptions-item label="项目名称">{{ detailProject.projectName }}</el-descriptions-item>
        <el-descriptions-item label="项目状态"
          ><el-tag :type="statusMeta(PROJECT_STATUS, detailProject.status).type">{{
            statusMeta(PROJECT_STATUS, detailProject.status).label
          }}</el-tag></el-descriptions-item
        >
        <el-descriptions-item label="合同信息">{{ detailProject.contractInfo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="备注">{{ detailProject.remark || '—' }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ proxy?.parseTime(detailProject.createTime) || '—' }}</el-descriptions-item>
      </el-descriptions>
      <template #footer><el-button @click="detailProject = undefined">关闭</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup name="GsProject" lang="ts">
import ProjectWorkspace from './ProjectWorkspace.vue';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { ArrowDown } from '@element-plus/icons-vue';
import { useElementSize } from '@vueuse/core';
import { checkPermi } from '@/utils/permission';
import { listProject, getProject, addProject, updateProject, delProject, changeProjectStatus } from '@/api/gs/project';
import { ProjectForm, ProjectQuery, ProjectVO } from '@/api/gs/project/types';
import { BRAND_TENANT_TIP_QUESTIONNAIRE, isDefaultTenant } from '../common/tenant';
import { PROJECT_STATUS, projectStatusOptions, statusMeta } from './status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const route = useRoute();
const router = useRouter();
const projectPath = route.path;
const projectId = computed(() => (route.path === projectPath && typeof route.query.projectId === 'string' ? route.query.projectId : ''));
const enter = (project: ProjectVO) => {
  router.push({ path: projectPath, query: { projectId: String(project.projectId) } });
};

const defaultTenant = computed(() => isDefaultTenant());

const projectList = ref<ProjectVO[]>([]);
const loading = ref(false);
const showSearch = ref(true);
const ids = ref<Array<number | string>>([]);
const total = ref(0);
const projectFormRef = ref<ElFormInstance>();
const detailProject = ref<ProjectVO>();
const canEdit = computed(() => checkPermi(['gs:project:edit']));
const canRemove = computed(() => checkPermi(['gs:project:remove']));
const tableContainer = ref<HTMLElement>();
const { width: tableWidth } = useElementSize(tableContainer);
// 列表窄于完整列最小宽度时，将状态与进度并入项目单元格。
const compactTable = computed(() => tableWidth.value > 0 && tableWidth.value < 820);
const progressPercent = (row: ProjectVO) =>
  Number(row.taskCount) > 0 ? Math.round((Number(row.releasedTaskCount) * 100) / Number(row.taskCount)) : 0;

const dialog = reactive<DialogOption>({
  visible: false,
  title: ''
});

const initFormData: ProjectForm = {
  projectId: undefined,
  projectName: '',
  contractInfo: '',
  status: '0',
  remark: ''
};

const data = reactive<PageData<ProjectForm, ProjectQuery>>({
  form: { ...initFormData },
  queryParams: {
    pageNum: 1,
    pageSize: 10,
    projectName: '',
    status: ''
  },
  rules: {
    projectName: [{ required: true, message: '项目名称不能为空', trigger: 'blur' }]
  }
});

const { queryParams, form, rules } = toRefs<PageData<ProjectForm, ProjectQuery>>(data);

/** 查询项目列表；默认租户下不发请求 */
const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listProject({ ...queryParams.value, includeProgress: true });
    projectList.value = res.rows;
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
  projectFormRef.value?.resetFields();
};

const handleQuery = () => {
  queryParams.value.pageNum = 1;
  getList();
};

const resetQuery = () => {
  // 从项目内返回后筛选表单会重新挂载，重置应清空条件。
  queryParams.value.projectName = '';
  queryParams.value.status = '';
  handleQuery();
};

const handleSelectionChange = (selection: ProjectVO[]) => {
  ids.value = selection.map((item) => item.projectId);
};

const handleAdd = () => {
  reset();
  dialog.visible = true;
  dialog.title = '添加项目';
};

const handleUpdate = async (row: ProjectVO) => {
  reset();
  const res = await getProject(row.projectId);
  Object.assign(form.value, res.data);
  dialog.visible = true;
  dialog.title = '修改项目';
};

const submitForm = () => {
  projectFormRef.value?.validate(async (valid: boolean) => {
    if (valid) {
      if (form.value.projectId) {
        await updateProject(form.value);
      } else {
        await addProject(form.value);
      }
      proxy?.$modal.msgSuccess('操作成功');
      dialog.visible = false;
      await getList();
    }
  });
};

/** 归档或恢复 */
const handleStatus = async (row: ProjectVO) => {
  const text = row.status === '0' ? '归档' : '恢复';
  await proxy?.$modal.confirm('确认要' + text + '项目"' + row.projectName + '"吗？');
  await changeProjectStatus(row.projectId, row.status === '0' ? '1' : '0');
  await getList();
  proxy?.$modal.msgSuccess(text + '成功');
};

/** 删除（行内单个，或勾选批量）；项目下有问卷时后端会拒绝 */
const handleDelete = async (row?: ProjectVO) => {
  const projectIds = row?.projectId || ids.value;
  await proxy?.$modal.confirm('是否确认删除选中的项目？');
  await delProject(projectIds);
  await getList();
  proxy?.$modal.msgSuccess('删除成功');
};

watch(
  [() => route.path, projectId],
  () => {
    if (route.path === projectPath && !projectId.value) {
      ids.value = [];
      getList();
    }
  },
  { immediate: true }
);
</script>

<style scoped>
.project-detail-page {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.project-table {
  min-width: 0;
}
.project-cell,
.project-progress-cell {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}
.project-name {
  width: fit-content;
  max-width: 100%;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--color-primary);
  font: inherit;
  font-weight: 600;
  text-align: left;
  overflow-wrap: anywhere;
  cursor: pointer;
}
.project-name:hover {
  text-decoration: underline;
}
.project-meta {
  color: var(--text-muted);
  font-size: var(--fs-meta);
  line-height: var(--lh-meta);
  overflow-wrap: anywhere;
}
.project-progress-cell {
  max-width: 300px;
}
.progress-values,
.project-compact-meta,
.project-row-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  min-width: 0;
}
.progress-values {
  justify-content: space-between;
  color: var(--text-secondary);
}
.metric-value {
  color: var(--text-primary);
  font-size: var(--fs-section);
  font-weight: 600;
}
.progress-values > strong {
  color: var(--color-primary);
  font-weight: 600;
}
.selection-count {
  color: var(--text-muted);
  font-size: var(--fs-meta);
}
.project-row-actions .el-button + .el-button {
  margin-left: 0;
}
.danger-action {
  color: var(--status-danger);
}
.project-description :deep(.el-descriptions__content) {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
