<template>
  <div :class="{ 'app-container p-2': !project }">
    <PageHeader v-if="!project" title="问卷" subtitle="按项目管理问卷：新建、设计、克隆、发布版本与批量导入题目" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_QUESTIONNAIRE" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
        <SurfaceCard v-show="showSearch" tier="lowest" class="filter-card">
          <el-form ref="queryFormRef" :model="queryParams" :inline="true">
            <el-form-item v-if="!project" label="项目" prop="projectId">
              <el-select
                v-model="queryParams.projectId"
                placeholder="全部项目（输入名称搜索）"
                clearable
                filterable
                remote
                reserve-keyword
                :remote-method="searchProjects"
                :loading="projectLoading"
                style="width: 220px"
              >
                <el-option v-for="p in projects" :key="p.projectId" :label="p.projectName" :value="p.projectId" />
              </el-select>
            </el-form-item>
            <el-form-item label="问卷名称" prop="questionnaireName">
              <el-input v-model="queryParams.questionnaireName" placeholder="请输入问卷名称" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="状态" prop="status">
              <el-select v-model="queryParams.status" placeholder="问卷状态" clearable style="width: 160px">
                <el-option v-for="opt in questionnaireStatusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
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
              <el-button v-hasPermi="['gs:questionnaire:add']" type="primary" plain icon="Plus" :disabled="project?.status === '1'" @click="handleAdd">新增</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button v-hasPermi="['gs:questionnaire:remove']" type="danger" plain icon="Delete" :disabled="multiple" @click="handleDelete()">删除</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button v-hasPermi="['gs:questionnaire:edit']" type="warning" plain icon="Download" @click="downloadTemplate">下载导题模板</el-button>
            </el-col>
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </el-row>
        </div>
        <el-table v-loading="loading" border :data="questionnaireList" :empty-text="project ? '当前项目下没有符合条件的问卷' : undefined" @selection-change="handleSelectionChange">
          <el-table-column type="selection" width="55" align="center" />
          <el-table-column label="问卷名称" align="center" prop="questionnaireName" show-overflow-tooltip />
          <el-table-column v-if="!project" label="所属项目" align="center" show-overflow-tooltip>
            <template #default="scope">{{ projectName(scope.row.projectId) }}</template>
          </el-table-column>
          <el-table-column label="计分模式" align="center" width="100">
            <template #default="scope">{{ scoreModeLabel(scope.row.scoreMode) }}</template>
          </el-table-column>
          <el-table-column label="最新版本" align="center" width="100">
            <template #default="scope">{{ scope.row.latestVersionNo > 0 ? 'v' + scope.row.latestVersionNo : '未发布' }}</template>
          </el-table-column>
          <el-table-column label="状态" align="center" width="90">
            <template #default="scope">
              <el-tag :type="statusMeta(QUESTIONNAIRE_STATUS, scope.row.status).type">{{ statusMeta(QUESTIONNAIRE_STATUS, scope.row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" align="center" prop="createTime" width="170">
            <template #default="scope">
              <span>{{ proxy?.parseTime(scope.row.createTime) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="420" align="center" class-name="small-padding fixed-width" fixed="right">
            <template #default="scope">
              <el-button v-hasPermi="['gs:questionnaire:edit']" link type="primary" icon="Edit" @click="handleDesign(scope.row)">设计</el-button>
              <el-button v-hasPermi="['gs:questionnaire:edit']" link type="primary" @click="handleUpdate(scope.row)">修改</el-button>
              <el-button v-hasPermi="['gs:questionnaire:add']" link type="primary" @click="handleClone(scope.row)">克隆</el-button>
              <el-button v-hasPermi="['gs:questionnaire:edit']" link type="primary" @click="handleImport(scope.row)">导入题目</el-button>
              <el-button v-hasPermi="['gs:questionnaire:query']" link type="primary" @click="handleVersions(scope.row)">版本</el-button>
              <el-button v-hasPermi="['gs:questionnaire:edit']" link type="primary" @click="handleStatus(scope.row)">
                {{ scope.row.status === '0' ? '停用' : '启用' }}
              </el-button>
              <el-button v-hasPermi="['gs:questionnaire:remove']" link type="danger" icon="Delete" @click="handleDelete(scope.row)">删除</el-button>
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
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属项目" prop="projectId">
          <span v-if="project">{{ project.projectName }}</span>
          <el-select
            v-else
            v-model="form.projectId"
            :disabled="!!form.questionnaireId"
            placeholder="输入项目名称搜索"
            filterable
            remote
            :remote-method="searchProjects"
            :loading="projectLoading"
            style="width: 100%"
          >
            <el-option
              v-for="p in projectOptions"
              :key="p.projectId"
              :label="p.projectName + (p.status === '1' ? '（已归档）' : '')"
              :value="p.projectId"
              :disabled="p.status === '1'"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="问卷名称" prop="questionnaireName">
          <el-input v-model="form.questionnaireName" maxlength="100" placeholder="请输入问卷名称" />
        </el-form-item>
        <el-form-item label="计分模式" prop="scoreMode">
          <el-radio-group v-model="form.scoreMode">
            <el-radio v-for="m in SCORE_MODES" :key="m.value" :value="m.value">{{ m.label }}</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" @click="submitForm">确 定</el-button>
          <el-button @click="cancel">取 消</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 克隆对话框 -->
    <el-dialog v-model="cloneDialog.visible" title="克隆问卷" width="520px" append-to-body>
      <el-form ref="cloneFormRef" :model="cloneForm" :rules="cloneRules" label-width="90px">
        <el-form-item label="目标项目" prop="projectId">
          <el-select
            v-model="cloneForm.projectId"
            placeholder="输入项目名称搜索"
            filterable
            remote
            :remote-method="searchProjects"
            :loading="projectLoading"
            style="width: 100%"
          >
            <el-option
              v-for="p in projectOptions"
              :key="p.projectId"
              :label="p.projectName + (p.status === '1' ? '（已归档）' : '')"
              :value="p.projectId"
              :disabled="p.status === '1'"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="问卷名称" prop="questionnaireName">
          <el-input v-model="cloneForm.questionnaireName" maxlength="100" placeholder="新问卷名称" />
        </el-form-item>
        <div class="el-upload__tip">克隆的是当前草稿，新问卷从未发布，需要重新试填后才能发布。</div>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" @click="submitClone">确 定</el-button>
          <el-button @click="cloneDialog.visible = false">取 消</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 导入题目 -->
    <el-dialog v-model="upload.open" :title="'导入题目：' + (importTarget?.questionnaireName ?? '')" width="440px" append-to-body>
      <el-upload
        ref="uploadRef"
        :limit="1"
        accept=".xlsx, .xls"
        :headers="upload.headers"
        :action="upload.url"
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
            <div class="el-upload__tip">题目会追加到草稿末尾，导入后需要重新试填。</div>
            <span>仅允许导入 xls、xlsx 格式文件。</span>
            <el-link type="primary" :underline="false" style="font-size: 12px; vertical-align: baseline" @click="downloadTemplate">下载模板</el-link>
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

    <!-- 版本列表 -->
    <el-dialog v-model="versionDialog.visible" :title="'版本：' + (versionDialog.name ?? '')" width="720px" append-to-body>
      <el-table v-loading="versionDialog.loading" border :data="versionDialog.list">
        <el-table-column label="版本" align="center" width="80">
          <template #default="scope">v{{ scope.row.versionNo }}</template>
        </el-table-column>
        <el-table-column label="计分模式" align="center" width="100">
          <template #default="scope">{{ scoreModeLabel(scope.row.scoreMode) }}</template>
        </el-table-column>
        <el-table-column label="状态" align="center" width="90">
          <template #default="scope">
            <el-tag :type="statusMeta(VERSION_STATUS, scope.row.status).type">{{ statusMeta(VERSION_STATUS, scope.row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="发布时间" align="center" prop="publishedTime" width="170">
          <template #default="scope">{{ proxy?.parseTime(scope.row.publishedTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" align="center">
          <template #default="scope">
            <el-button v-hasPermi="['gs:questionnaire:query']" link type="primary" @click="handleVersionDetail(scope.row)">题目表</el-button>
            <el-button v-hasPermi="['gs:questionnaire:edit']" link type="primary" @click="handleVersionStatus(scope.row)">
              {{ scope.row.status === '0' ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <!-- 版本题目表 -->
    <el-dialog v-model="detailDialog.visible" :title="'题目表：v' + (detailDialog.versionNo ?? '')" width="1000px" append-to-body>
      <el-table v-loading="detailDialog.loading" border :data="detailDialog.questions" max-height="520">
        <el-table-column label="#" type="index" width="50" align="center" />
        <el-table-column label="模块" align="center" width="140" show-overflow-tooltip>
          <template #default="scope">{{ moduleTitle(scope.row.moduleKey) }}</template>
        </el-table-column>
        <el-table-column label="题目" prop="title" show-overflow-tooltip min-width="180" />
        <el-table-column label="题型" align="center" width="90">
          <template #default="scope">{{ KIND_LABELS[scope.row.kind as Kind] ?? scope.row.kind }}</template>
        </el-table-column>
        <el-table-column label="分值" prop="score" align="center" width="70" />
        <el-table-column label="权重" prop="weight" align="center" width="70" />
        <el-table-column label="必答" align="center" width="60">
          <template #default="scope">{{ scope.row.required ? '是' : '' }}</template>
        </el-table-column>
        <el-table-column label="评分来源" align="center" width="100">
          <template #default="scope">{{ SCORE_SOURCE_LABELS[scope.row.scoreSource as ScoreSource] ?? '' }}</template>
        </el-table-column>
        <el-table-column label="访问员不可见" align="center" width="110">
          <template #default="scope">{{ scope.row.hiddenFromVisitor ? '是' : '' }}</template>
        </el-table-column>
        <el-table-column label="客户不可见" align="center" width="100">
          <template #default="scope">{{ scope.row.hiddenFromClient ? '是' : '' }}</template>
        </el-table-column>
        <el-table-column label="选项与跳转" min-width="200" show-overflow-tooltip>
          <template #default="scope">{{ optionSummary(scope.row) }}</template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup name="GsQuestionnaire" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { getProject, listProject } from '@/api/gs/project';
import { ProjectVO } from '@/api/gs/project/types';
import {
  listQuestionnaire,
  getQuestionnaire,
  addQuestionnaire,
  updateQuestionnaire,
  delQuestionnaire,
  changeQuestionnaireStatus,
  cloneQuestionnaire,
  listQuestionnaireVersions,
  getQuestionnaireVersion,
  changeVersionStatus,
  questionnaireImportUrl,
  QUESTIONNAIRE_IMPORT_TEMPLATE
} from '@/api/gs/questionnaire';
import {
  QuestionnaireCloneForm,
  QuestionnaireForm,
  QuestionnaireQuery,
  QuestionnaireVO,
  VersionDetail,
  VersionQuestionRow,
  VersionVO
} from '@/api/gs/questionnaire/types';
import { globalHeaders } from '@/utils/request';
import { checkPermi } from '@/utils/permission';
import { BRAND_TENANT_TIP_QUESTIONNAIRE, isDefaultTenant } from '../common/tenant';
import { QUESTIONNAIRE_STATUS, SCORE_MODES, VERSION_STATUS, questionnaireStatusOptions, scoreModeLabel, statusMeta } from './status';
import { KIND_LABELS, Kind, SCORE_SOURCE_LABELS, ScoreSource } from './schema/convert';
import { DESIGNER_PATH } from './designerPath';

const props = defineProps<{ project?: ProjectVO }>();
const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const router = useRouter();

const defaultTenant = computed(() => isDefaultTenant());

const questionnaireList = ref<QuestionnaireVO[]>([]);
const projects = ref<ProjectVO[]>(props.project ? [props.project] : []);
const loading = ref(false);
const showSearch = ref(true);
const ids = ref<Array<number | string>>([]);
const multiple = ref(true);
const total = ref(0);
const queryFormRef = ref<ElFormInstance>();
const formRef = ref<ElFormInstance>();
const cloneFormRef = ref<ElFormInstance>();
const uploadRef = ref<ElUploadInstance>();

const dialog = reactive<DialogOption>({ visible: false, title: '' });
const cloneDialog = reactive({ visible: false, sourceId: '' as number | string });
const importTarget = ref<QuestionnaireVO>();

const upload = reactive<ImportOption>({
  open: false,
  title: '',
  isUploading: false,
  updateSupport: 0,
  headers: globalHeaders(),
  url: ''
});

const versionDialog = reactive({ visible: false, loading: false, name: '' as string | undefined, list: [] as VersionVO[] });
const detailDialog = reactive({
  visible: false,
  loading: false,
  versionNo: undefined as number | undefined,
  questions: [] as VersionQuestionRow[],
  modules: [] as VersionDetail['modules']
});

const initFormData: QuestionnaireForm = {
  questionnaireId: undefined,
  projectId: props.project?.projectId,
  questionnaireName: '',
  scoreMode: 'pass_rate'
};

const data = reactive<PageData<QuestionnaireForm, QuestionnaireQuery>>({
  form: { ...initFormData },
  queryParams: {
    pageNum: 1,
    pageSize: 10,
    projectId: props.project?.projectId,
    questionnaireName: '',
    status: ''
  },
  rules: {
    projectId: [{ required: true, message: '请选择所属项目', trigger: 'change' }],
    questionnaireName: [{ required: true, message: '问卷名称不能为空', trigger: 'blur' }],
    scoreMode: [{ required: true, message: '请选择计分模式', trigger: 'change' }]
  }
});
const { queryParams, form, rules } = toRefs<PageData<QuestionnaireForm, QuestionnaireQuery>>(data);

const cloneForm = reactive<QuestionnaireCloneForm>({ projectId: '', questionnaireName: '' });
const cloneRules = {
  projectId: [{ required: true, message: '请选择目标项目', trigger: 'change' }],
  questionnaireName: [{ required: true, message: '问卷名称不能为空', trigger: 'blur' }]
};

/** 新增和克隆时可选的项目：进行中的在前 */
const projectOptions = computed(() => projects.value);

const projectName = (id: number | string) => projects.value.find((p) => String(p.projectId) === String(id))?.projectName ?? String(id);

const projectLoading = ref(false);
/** 按项目名远程搜索（每次取前 30 条）；已选中的项目保留在选项里，避免显示成编号 */
const searchProjects = async (keyword = '', keep: Array<number | string | undefined> = []) => {
  if (defaultTenant.value) return;
  projectLoading.value = true;
  try {
    const res = await listProject({ pageNum: 1, pageSize: 30, projectName: keyword });
    const kept = projects.value.filter((p) => keep.some((k) => k !== undefined && String(k) === String(p.projectId)) && !res.rows.some((r) => r.projectId === p.projectId));
    projects.value = [...kept, ...res.rows];
  } finally {
    projectLoading.value = false;
  }
};

/** 列表里出现的项目名要能显示：缺的按编号补查 */
const ensureProjects = async (ids: Array<number | string>) => {
  for (const id of new Set(ids.map(String))) {
    if (projects.value.some((p) => String(p.projectId) === id)) continue;
    try {
      const res = await getProject(id);
      if (res.data) projects.value = [...projects.value, res.data];
    } catch {
      /* 找不到就显示编号 */
    }
  }
};

/** 查询问卷列表；默认租户下不发请求 */
const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listQuestionnaire(queryParams.value);
    questionnaireList.value = res.rows;
    total.value = res.total;
    if (!props.project) await ensureProjects(res.rows.map((r) => r.projectId));
  } finally {
    loading.value = false;
  }
};

const reset = () => {
  form.value = { ...initFormData };
  formRef.value?.resetFields();
};

const cancel = () => {
  reset();
  dialog.visible = false;
};

const handleQuery = () => {
  queryParams.value.pageNum = 1;
  getList();
};

const resetQuery = () => {
  queryFormRef.value?.resetFields();
  handleQuery();
};

const handleSelectionChange = (selection: QuestionnaireVO[]) => {
  ids.value = selection.map((item) => item.questionnaireId);
  multiple.value = !selection.length;
};

const handleAdd = () => {
  reset();
  dialog.visible = true;
  dialog.title = '添加问卷';
};

const handleUpdate = async (row: QuestionnaireVO) => {
  reset();
  const res = await getQuestionnaire(row.questionnaireId);
  const d = res.data;
  Object.assign(form.value, {
    questionnaireId: d.questionnaireId,
    projectId: d.projectId,
    questionnaireName: d.questionnaireName,
    scoreMode: d.scoreMode
  });
  if (!props.project) await ensureProjects([d.projectId]);
  dialog.visible = true;
  dialog.title = '修改问卷';
};

const submitForm = () => {
  formRef.value?.validate(async (valid: boolean) => {
    if (valid) {
      if (form.value.questionnaireId) {
        await updateQuestionnaire(form.value);
        proxy?.$modal.msgSuccess('操作成功');
        dialog.visible = false;
        await getList();
      } else {
        const res = await addQuestionnaire(form.value);
        proxy?.$modal.msgSuccess('操作成功');
        dialog.visible = false;
        await getList();
        // 项目页只有新增权限时留在列表；切走项目后忽略迟到的跳转。
        if (res.data && (!props.project || (active && checkPermi(['gs:questionnaire:edit'])))) {
          router.push({ path: DESIGNER_PATH, query: { id: String(res.data) } });
        }
      }
    }
  });
};

const handleDesign = (row: QuestionnaireVO) => {
  router.push({ path: DESIGNER_PATH, query: { id: String(row.questionnaireId) } });
};

const handleClone = (row: QuestionnaireVO) => {
  cloneDialog.sourceId = row.questionnaireId;
  cloneForm.projectId = row.projectId;
  cloneForm.questionnaireName = row.questionnaireName + '（副本）';
  if (props.project) searchProjects('', [row.projectId]);
  else ensureProjects([row.projectId]);
  cloneFormRef.value?.clearValidate();
  cloneDialog.visible = true;
};

const submitClone = () => {
  cloneFormRef.value?.validate(async (valid: boolean) => {
    if (valid) {
      await cloneQuestionnaire(cloneDialog.sourceId, { ...cloneForm });
      proxy?.$modal.msgSuccess('克隆成功');
      cloneDialog.visible = false;
      await getList();
    }
  });
};

/** 启用或停用 */
const handleStatus = async (row: QuestionnaireVO) => {
  const text = row.status === '0' ? '停用' : '启用';
  await proxy?.$modal.confirm('确认要' + text + '问卷"' + row.questionnaireName + '"吗？');
  await changeQuestionnaireStatus(row.questionnaireId, row.status === '0' ? '1' : '0');
  await getList();
  proxy?.$modal.msgSuccess(text + '成功');
};

/** 删除（从未发布的才能删，后端校验） */
const handleDelete = async (row?: QuestionnaireVO) => {
  const qids = row?.questionnaireId || ids.value;
  await proxy?.$modal.confirm('是否确认删除选中的问卷？只有从未发布的问卷能删除。');
  await delQuestionnaire(qids);
  await getList();
  proxy?.$modal.msgSuccess('删除成功');
};

// ---- 导入题目与模板

const downloadTemplate = () => {
  proxy?.download(QUESTIONNAIRE_IMPORT_TEMPLATE, {}, `questionnaire_template_${new Date().getTime()}.xlsx`);
};

const handleImport = (row: QuestionnaireVO) => {
  importTarget.value = row;
  upload.url = import.meta.env.VITE_APP_BASE_API + questionnaireImportUrl(row.questionnaireId);
  upload.headers = globalHeaders();
  upload.open = true;
};

const handleFileUploadProgress = () => {
  upload.isUploading = true;
};

const escapeHtml = (text: string) => text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

/** 显示后端返回的导入结果：先转义再按换行逐行显示 */
const handleFileSuccess = (response: any, file: UploadFile) => {
  upload.isUploading = false;
  const msg = escapeHtml(String(response?.msg ?? '')).replace(/\r?\n/g, '<br/>');
  // 业务失败（code 不是 200）：保留对话框，已选文件留在列表里，方便改完重传
  if (response?.code !== undefined && response.code !== 200) {
    file.status = 'ready';
    ElMessageBox.alert("<div style='overflow: auto;overflow-x: hidden;max-height: 70vh;padding: 10px 20px 0;'>" + msg + '</div>', '导入失败', {
      dangerouslyUseHTMLString: true,
      type: 'error'
    });
    return;
  }
  upload.open = false;
  uploadRef.value?.handleRemove(file);
  ElMessageBox.alert("<div style='overflow: auto;overflow-x: hidden;max-height: 70vh;padding: 10px 20px 0;'>" + msg + '</div>', '导入结果', {
    dangerouslyUseHTMLString: true
  });
  getList();
};

const handleFileError = (_err: Error, file: UploadFile) => {
  upload.isUploading = false;
  file.status = 'ready';
  proxy?.$modal.msgError('导入失败');
};

const submitFileForm = () => {
  uploadRef.value?.submit();
};

// ---- 版本

const handleVersions = async (row: QuestionnaireVO) => {
  versionDialog.name = row.questionnaireName;
  versionDialog.list = [];
  versionDialog.visible = true;
  versionDialog.loading = true;
  try {
    const res = await listQuestionnaireVersions(row.questionnaireId);
    versionDialog.list = res.data;
  } finally {
    versionDialog.loading = false;
  }
};

const handleVersionStatus = async (v: VersionVO) => {
  const text = v.status === '0' ? '停用' : '启用';
  await proxy?.$modal.confirm('确认要' + text + '版本 v' + v.versionNo + ' 吗？');
  await changeVersionStatus(v.versionId, v.status === '0' ? '1' : '0');
  v.status = v.status === '0' ? '1' : '0';
  proxy?.$modal.msgSuccess(text + '成功');
  getList();
};

const handleVersionDetail = async (v: VersionVO) => {
  detailDialog.versionNo = v.versionNo;
  detailDialog.questions = [];
  detailDialog.modules = [];
  detailDialog.visible = true;
  detailDialog.loading = true;
  try {
    const res = await getQuestionnaireVersion(v.versionId);
    detailDialog.questions = res.data.questions;
    detailDialog.modules = res.data.modules;
  } finally {
    detailDialog.loading = false;
  }
};

const moduleTitle = (key: string) => detailDialog.modules.find((m) => m.moduleKey === key)?.title ?? key;

const optionSummary = (q: VersionQuestionRow) => {
  const opts = q.options ?? [];
  if (!opts.length) return '';
  const jumps = q.jumps ?? {};
  return opts
    .map((o) => {
      const s = o.label + (o.score ? '(' + o.score + ')' : '');
      return jumps[o.value] ? s + ' → ' + (jumps[o.value] === '$end' ? '问卷末尾' : jumps[o.value]) : s;
    })
    .join('；');
};

let active = true;
onMounted(async () => {
  if (!props.project) await searchProjects();
  getList();
});
onDeactivated(() => { active = false; });
onBeforeUnmount(() => { active = false; });
onActivated(() => {
  if (!active && props.project) getList();
  active = true;
});
</script>

<style scoped>
.filter-card { margin-bottom: var(--space-4, 16px); }
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-actions { padding: 16px 16px 0; }
.table-pagination { padding: 0 16px 16px; display: flex; justify-content: flex-end; }
</style>
