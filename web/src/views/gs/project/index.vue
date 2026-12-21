<template>
  <div class="app-container p-2">
    <PageHeader v-if="!projectId" title="项目" subtitle="管理项目问卷、审查轮次和门店任务" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_QUESTIONNAIRE" type="warning" show-icon :closable="false" class="mb-2" />
    <ProjectWorkspace
      v-else-if="projectId"
      :key="projectId"
      :project-id="projectId"
      :initial-project="projectList.find((p) => String(p.projectId) === projectId)"
      @back="router.push({ path: projectPath })"
    />
    <template v-else>
      <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
        <SurfaceCard v-show="showSearch" tier="lowest" class="filter-card">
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
              <el-button icon="Refresh" @click="resetQuery">重置</el-button>
            </el-form-item>
          </el-form>
        </SurfaceCard>
      </transition>

      <SurfaceCard tier="lowest" no-pad class="table-card">
        <div class="table-actions">
          <el-row :gutter="10" class="mb8">
            <el-col :span="1.5">
              <el-button v-hasPermi="['gs:project:add']" type="primary" plain icon="Plus" @click="handleAdd">新增</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button v-hasPermi="['gs:project:remove']" type="danger" plain icon="Delete" :disabled="multiple" @click="handleDelete()">删除</el-button>
            </el-col>
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </el-row>
        </div>
        <el-table v-loading="loading" border :data="projectList" @selection-change="handleSelectionChange">
          <el-table-column type="selection" width="55" align="center" />
          <el-table-column label="项目名称" min-width="160" align="center" prop="projectName" show-overflow-tooltip />
          <el-table-column label="合同信息" align="center" prop="contractInfo" show-overflow-tooltip />
          <el-table-column label="状态" align="center" width="90">
            <template #default="scope">
              <el-tag :type="statusMeta(PROJECT_STATUS, scope.row.status).type">{{ statusMeta(PROJECT_STATUS, scope.row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="备注" align="center" prop="remark" show-overflow-tooltip />
          <el-table-column label="创建时间" align="center" prop="createTime" width="170">
            <template #default="scope">
              <span>{{ proxy?.parseTime(scope.row.createTime) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="360" align="center" class-name="small-padding fixed-width" fixed="right">
            <template #default="scope">
              <el-button v-hasPermi="['gs:questionnaire:list']" link type="primary" @click="enter(scope.row, 'questionnaires')">问卷管理</el-button>
              <el-button v-hasPermi="['gs:round:list']" link type="primary" @click="enter(scope.row, 'rounds')">轮次与任务</el-button>
              <el-button v-hasPermi="['gs:project:edit']" link type="primary" icon="Edit" @click="handleUpdate(scope.row)">修改</el-button>
              <el-button v-hasPermi="['gs:project:edit']" link type="primary" @click="handleStatus(scope.row)">
                {{ scope.row.status === '0' ? '归档' : '恢复' }}
              </el-button>
              <el-button v-hasPermi="['gs:project:remove']" link type="danger" icon="Delete" @click="handleDelete(scope.row)">删除</el-button>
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
    <el-dialog v-model="dialog.visible" :title="dialog.title" width="560px" append-to-body>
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
          <el-button type="primary" @click="submitForm">确 定</el-button>
          <el-button @click="cancel">取 消</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsProject" lang="ts">
import ProjectWorkspace from './ProjectWorkspace.vue';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { listProject, getProject, addProject, updateProject, delProject, changeProjectStatus } from '@/api/gs/project';
import { ProjectForm, ProjectQuery, ProjectVO } from '@/api/gs/project/types';
import { BRAND_TENANT_TIP_QUESTIONNAIRE, isDefaultTenant } from '../common/tenant';
import { PROJECT_STATUS, projectStatusOptions, statusMeta } from './status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const route = useRoute();
const router = useRouter();
const projectPath = route.path;
const projectId = computed(() => route.path === projectPath && typeof route.query.projectId === 'string' ? route.query.projectId : '');
const enter = (project: ProjectVO, tab: string) => {
  router.push({ path: projectPath, query: { projectId: String(project.projectId), tab } });
};

const defaultTenant = computed(() => isDefaultTenant());

const projectList = ref<ProjectVO[]>([]);
const loading = ref(false);
const showSearch = ref(true);
const ids = ref<Array<number | string>>([]);
const multiple = ref(true);
const total = ref(0);
const projectFormRef = ref<ElFormInstance>();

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
    const res = await listProject(queryParams.value);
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
  multiple.value = !selection.length;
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

watch([() => route.path, projectId], () => {
  if (route.path === projectPath && !projectId.value) {
    ids.value = [];
    multiple.value = true;
    getList();
  }
}, { immediate: true });
</script>

<style scoped>
.filter-card { margin-bottom: var(--space-4, 16px); }
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-actions { padding: 16px 16px 0; }
.table-pagination { padding: 0 16px 16px; display: flex; justify-content: flex-end; }
</style>
