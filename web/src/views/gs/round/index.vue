<template>
  <div :class="{ 'app-container p-2': !project }">
    <PageHeader v-if="!project" title="轮次" subtitle="按项目创建轮次，维护当轮门店名单，发布后按名单生成单店任务" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_ROUND" type="warning" show-icon :closable="false" class="mb-2" />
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
                :remote-method="searchFilterProjects"
                :loading="filterProjectLoading"
                style="width: 220px"
              >
                <el-option v-for="p in filterProjects" :key="p.projectId" :label="p.projectName" :value="p.projectId" />
              </el-select>
            </el-form-item>
            <el-form-item label="轮次名称" prop="roundName">
              <el-input v-model="queryParams.roundName" placeholder="请输入轮次名称" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="状态" prop="status">
              <el-select v-model="queryParams.status" placeholder="轮次状态" clearable style="width: 160px">
                <el-option v-for="opt in roundStatusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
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
              <el-button v-if="canChooseVersion" v-hasPermi="['gs:round:add']" type="primary" plain icon="Plus" @click="handleAdd">{{ project ? '创建轮次' : '新增' }}</el-button>
            </el-col>
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </el-row>
        </div>
        <el-table v-loading="loading" border :data="roundList" :empty-text="project ? '当前项目下没有符合条件的轮次' : undefined">
          <el-table-column v-if="!project" label="项目" align="center" prop="projectName" show-overflow-tooltip />
          <el-table-column label="轮次名称" :min-width="project ? 140 : undefined" align="center" prop="roundName" show-overflow-tooltip />
          <el-table-column label="问卷版本" :min-width="project ? 170 : undefined" align="center" show-overflow-tooltip>
            <template #default="scope">{{ scope.row.questionnaireName }} v{{ scope.row.versionNo }}</template>
          </el-table-column>
          <el-table-column v-if="project" label="门店与任务" align="center" width="156">
            <template #default="{ row }">{{ row.storeCount }} 家店 · {{ row.taskCount }} 个任务</template>
          </el-table-column>
          <el-table-column label="起止日期" align="center" width="200">
            <template #default="scope">{{ scope.row.startDate }} ~ {{ scope.row.endDate }}</template>
          </el-table-column>
          <el-table-column label="要求准入" align="center" width="90">
            <template #default="scope">{{ scope.row.admissionRequired ? '是' : '否' }}</template>
          </el-table-column>
          <el-table-column label="状态" align="center" width="90">
            <template #default="scope">
              <el-tag :type="statusMeta(ROUND_STATUS, scope.row.status).type">{{ statusMeta(ROUND_STATUS, scope.row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="!project" label="名单店数" align="center" prop="storeCount" width="90" />
          <el-table-column v-if="!project" label="任务数" align="center" prop="taskCount" width="80" />
          <el-table-column label="发布时间" align="center" width="170">
            <template #default="scope">{{ proxy?.parseTime(scope.row.publishedTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" :width="project ? 300 : 360" align="center" class-name="small-padding fixed-width" fixed="right">
            <template #default="scope">
              <el-button v-hasPermi="['gs:round:query']" link type="primary" @click="handleStores(scope.row)">名单</el-button>
              <slot name="actions" :round="scope.row" />
              <template v-if="scope.row.status === 'draft'">
                <el-button v-if="canChooseVersion" v-hasPermi="['gs:round:edit']" link type="primary" icon="Edit" @click="handleUpdate(scope.row)">修改</el-button>
                <el-button v-if="!project || project.status === '0'" v-hasPermi="['gs:round:publish']" link type="success" @click="handlePublish(scope.row)">发布</el-button>
                <el-button v-hasPermi="['gs:round:remove']" link type="danger" icon="Delete" @click="handleDelete(scope.row)">删除</el-button>
              </template>
              <el-button v-if="scope.row.status === 'running'" v-hasPermi="['gs:round:status']" link type="warning" @click="handleClosing(scope.row)">收尾</el-button>
              <el-button v-if="scope.row.status === 'closing'" v-hasPermi="['gs:round:status']" link type="warning" @click="handleFinish(scope.row)">完结</el-button>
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

    <!-- 新增修改 -->
    <el-dialog v-model="dialog.visible" :title="dialog.title" width="560px" append-to-body destroy-on-close>
      <el-form ref="roundFormRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="项目" prop="projectId">
          <span v-if="project">{{ project.projectName }}</span>
          <el-select
            v-else
            v-model="form.projectId"
            placeholder="输入名称搜索项目"
            filterable
            remote
            reserve-keyword
            :remote-method="searchProjects"
            :loading="projectLoading"
            style="width: 100%"
            @change="handleProjectChange"
          >
            <el-option v-for="p in projects" :key="p.projectId" :label="p.projectName" :value="p.projectId" />
          </el-select>
        </el-form-item>
        <el-form-item label="问卷" prop="questionnaireId">
          <el-select
            v-model="questionnaireId"
            :placeholder="project ? '请选择已发布的问卷' : '先选择项目，可输入问卷名称搜索'"
            :no-data-text="project ? '暂无可用问卷，请检查发布和启用状态' : undefined"
            filterable
            :loading="questionnaireLoading"
            :disabled="!form.projectId"
            style="width: 100%"
            @change="handleQuestionnaireChange"
          >
            <el-option v-for="q in questionnaires" :key="q.questionnaireId" :label="q.questionnaireName" :value="q.questionnaireId" />
          </el-select>
        </el-form-item>
        <el-form-item label="问卷版本" prop="versionId">
          <el-select v-model="form.versionId" placeholder="选择可用版本" :no-data-text="project ? '暂无可用版本' : undefined" :disabled="!questionnaireId" style="width: 100%">
            <el-option v-for="v in versions" :key="v.versionId" :label="'v' + v.versionNo" :value="v.versionId" />
          </el-select>
        </el-form-item>
        <el-form-item label="轮次名称" prop="roundName">
          <el-input v-model="form.roundName" maxlength="100" placeholder="请输入轮次名称" />
        </el-form-item>
        <el-form-item label="起止日期" prop="startDate">
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="要求准入" prop="admissionRequired">
          <el-switch v-model="form.admissionRequired" />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" @click="submitForm">确 定</el-button>
          <el-button @click="cancel">取 消</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 完结失败原因 -->
    <el-dialog v-model="finishFail.visible" :title="'无法完结轮次：' + finishFail.roundName" width="560px" append-to-body>
      <el-alert title="以下原因需要先处理" type="warning" show-icon :closable="false" class="mb-2" />
      <ol class="finish-reasons">
        <li v-for="(line, i) in finishFail.lines" :key="i">{{ line }}</li>
      </ol>
      <template #footer>
        <el-button type="primary" @click="finishFail.visible = false">知道了</el-button>
      </template>
    </el-dialog>

    <!-- 名单抽屉 -->
    <el-drawer v-model="drawer.visible" :title="'当轮名单：' + (drawer.round?.roundName ?? '')" size="760px" append-to-body>
      <div class="mb-2">
        <el-button v-if="drawer.round?.status === 'draft'" v-hasPermi="['gs:round:edit']" type="info" plain icon="Upload" @click="handleImport">导入</el-button>
        <el-button
          v-if="drawer.round?.status === 'draft' || drawer.round?.status === 'running'"
          v-hasPermi="['gs:round:edit']"
          type="primary"
          plain
          icon="Plus"
          @click="handleAddStores"
        >
          {{ drawer.round?.status === 'running' ? '增补门店' : '手工加入' }}
        </el-button>
        <el-button
          v-if="drawer.round?.status === 'draft'"
          v-hasPermi="['gs:round:edit']"
          type="danger"
          plain
          icon="Delete"
          :disabled="!storeIds.length"
          @click="handleDelStores()"
        >
          删除
        </el-button>
      </div>
      <el-table v-loading="drawer.loading" border :data="drawer.list" @selection-change="(rows: RoundStoreVO[]) => (storeIds = rows.map((r) => r.id))">
        <el-table-column v-if="drawer.round?.status === 'draft'" type="selection" width="50" align="center" />
        <el-table-column label="门店编码" prop="storeCode" width="130" />
        <el-table-column label="门店名称" prop="storeName" show-overflow-tooltip />
        <el-table-column label="城市" prop="city" width="90" />
        <el-table-column label="大区" prop="region" width="90" />
        <el-table-column label="基准价" prop="basePrice" width="100" align="right" />
        <el-table-column v-if="drawer.round?.status === 'draft'" label="操作" width="80" align="center">
          <template #default="scope">
            <el-button v-hasPermi="['gs:round:edit']" link type="danger" @click="handleDelStores(scope.row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>

    <!-- 导入名单 -->
    <el-dialog v-model="importDialog.visible" title="导入当轮名单" width="560px" append-to-body @closed="importDialog.result = null">
      <el-form label-width="80px">
        <el-form-item label="导入方式">
          <el-radio-group v-model="importDialog.mode">
            <el-radio value="replace">覆盖现有名单</el-radio>
            <el-radio value="append">追加到现有名单</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="文件">
          <el-upload
            ref="uploadRef"
            :limit="1"
            accept=".xlsx, .xls"
            :headers="importDialog.headers"
            :action="importDialog.url"
            name="file"
            :data="{ mode: importDialog.mode }"
            :disabled="importDialog.uploading"
            :on-progress="() => (importDialog.uploading = true)"
            :on-success="handleImportSuccess"
            :on-error="handleImportError"
            :auto-upload="false"
            drag
            style="width: 100%"
          >
            <el-icon class="el-icon--upload"><i-ep-upload-filled /></el-icon>
            <div class="el-upload__text">将文件拖到此处，或<em>点击上传</em></div>
            <template #tip>
              <div class="el-upload__tip">Excel 两列：门店编码、基准价。匹配不上的编码会逐行列出，整批不写入。</div>
            </template>
          </el-upload>
        </el-form-item>
      </el-form>
      <template v-if="importDialog.result">
        <el-alert
          :title="importDialog.result.ok ? '导入成功，共 ' + importDialog.result.successCount + ' 行' : '导入失败，整批未写入，共 ' + importDialog.result.failCount + ' 行有问题'"
          :type="importDialog.result.ok ? 'success' : 'error'"
          show-icon
          :closable="false"
          class="mb-2"
        />
        <el-table v-if="importDialog.result.rows.length" border :data="importDialog.result.rows" max-height="260">
          <el-table-column label="行号" prop="rowNum" width="70" align="center" />
          <el-table-column label="门店编码" prop="storeCode" width="130" />
          <el-table-column label="错误" prop="message" show-overflow-tooltip />
        </el-table>
        <div v-else-if="!importDialog.result.ok && importDialog.result.msg" class="el-upload__tip">{{ importDialog.result.msg }}</div>
      </template>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" :loading="importDialog.uploading" @click="uploadRef?.submit()">确 定</el-button>
          <el-button @click="importDialog.visible = false">关 闭</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 手工选店 -->
    <el-dialog v-model="addDialog.visible" :title="drawer.round?.status === 'running' ? '增补门店' : '手工加入名单'" width="640px" append-to-body>
      <el-alert v-if="drawer.round?.status === 'running'" title="轮次已发布，增补的门店会直接生成任务" type="info" show-icon :closable="false" class="mb-2" />
      <div v-for="(item, i) in addDialog.items" :key="i" class="add-row">
        <el-select
          v-model="item.storeId"
          placeholder="输入门店名称搜索（仅启用门店）"
          filterable
          remote
          reserve-keyword
          :remote-method="searchStores"
          :loading="storeLoading"
          style="flex: 1"
        >
          <el-option v-for="s in stores" :key="s.storeId" :label="s.storeCode + ' ' + s.storeName" :value="s.storeId" />
        </el-select>
        <el-input-number v-model="item.basePrice" :min="0" :precision="2" :controls="false" placeholder="基准价" style="width: 130px" />
        <el-button link type="danger" icon="Delete" :disabled="addDialog.items.length === 1" @click="addDialog.items.splice(i, 1)" />
      </div>
      <el-button link type="primary" icon="Plus" @click="addDialog.items.push({ storeId: undefined, basePrice: undefined })">再加一家</el-button>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" :loading="addDialog.submitting" @click="submitAddStores">确 定</el-button>
          <el-button @click="addDialog.visible = false">取 消</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsRound" lang="ts">
import type { ProjectVO } from '@/api/gs/project/types';
import { checkPermi } from '@/utils/permission';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { listRound, listRoundProjectOptions, listRoundFormProjectOptions, addRound, updateRound, delRound, publishRound, closingRound, finishRound, listRoundStores, addRoundStores, delRoundStores, roundStoresImportUrl } from '@/api/gs/round';
import { RoundForm, RoundImportResult, RoundQuery, RoundStoreVO, RoundVO } from '@/api/gs/round/types';
import { useRemoteOptions } from '../common/remoteOptions';
import { listQuestionnaire, listQuestionnaireVersions } from '@/api/gs/questionnaire';
import { QuestionnaireVO, VersionVO } from '@/api/gs/questionnaire/types';
import { listStore } from '@/api/gs/store';
import { StoreVO } from '@/api/gs/store/types';
import { globalHeaders } from '@/utils/request';
import { ask } from '../common/confirm';
import { BRAND_TENANT_TIP_ROUND, isDefaultTenant } from '../common/tenant';
import { splitReasons } from '../settlement/settlement';
import { ROUND_STATUS, roundStatusOptions, statusMeta } from './status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const props = defineProps<{ project?: ProjectVO }>();
const canChooseVersion = computed(() => !props.project || (
  props.project.status === '0' && checkPermi(['gs:questionnaire:list']) && checkPermi(['gs:questionnaire:query'])
));
const defaultTenant = computed(() => isDefaultTenant());

const roundList = ref<RoundVO[]>([]);
const loading = ref(false);
const showSearch = ref(true);
const total = ref(0);
const queryFormRef = ref<ElFormInstance>();
const roundFormRef = ref<ElFormInstance>();
const uploadRef = ref<ElUploadInstance>();

const dialog = reactive<DialogOption>({ visible: false, title: '' });

const initFormData: RoundForm = {
  roundId: undefined,
  projectId: props.project?.projectId,
  roundName: '',
  versionId: undefined,
  startDate: '',
  endDate: '',
  admissionRequired: false
};

const data = reactive<PageData<RoundForm, RoundQuery>>({
  form: { ...initFormData },
  queryParams: { pageNum: 1, pageSize: 10, projectId: props.project?.projectId, roundName: '', status: '' },
  rules: {
    projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
    versionId: [{ required: true, message: '请选择问卷版本', trigger: 'change' }],
    roundName: [{ required: true, message: '轮次名称不能为空', trigger: 'blur' }],
    startDate: [{ required: true, message: '请选择起止日期', trigger: 'change' }]
  }
});
const { queryParams, form, rules } = toRefs<PageData<RoundForm, RoundQuery>>(data);

// ---- 项目、问卷、版本
const { options: filterProjects, loading: filterProjectLoading, search: searchFilterProjects } = useRemoteOptions(
  listRoundProjectOptions, (p) => p.projectId, computed(() => queryParams.value.projectId)
);
const { options: projects, loading: projectLoading, search: searchProjects } = useRemoteOptions(
  listRoundFormProjectOptions, (p) => p.projectId, computed(() => form.value.projectId)
);
const questionnaires = ref<QuestionnaireVO[]>([]);
const versions = ref<VersionVO[]>([]);
const questionnaireId = ref<number | string | undefined>(undefined);

// 切换项目、问卷或重开弹窗后，丢弃上一次选择的异步结果。
let selectionSeq = 0;
const questionnaireLoading = ref(false);

const loadVersions = async (qid: number | string, versionId?: number | string) => {
  const seq = ++selectionSeq;
  const res = await listQuestionnaireVersions(qid);
  if (seq !== selectionSeq) return;
  versions.value = (res.data ?? []).filter((v) => v.status === '0' && (!props.project || String(v.questionnaireId) === String(qid)));
  if (props.project && !versions.value.length) {
    questionnaireId.value = undefined;
    questionnaires.value = questionnaires.value.filter((q) => q.questionnaireId !== qid);
    proxy?.$modal.msgWarning('该问卷暂无可用版本，请重新选择');
  }
  // 仅回显仍可用的原版本，已停用时让用户重新选。
  form.value.versionId = versions.value.find((v) => String(v.versionId) === String(versionId))?.versionId;
};

const loadQuestionnaires = async (projectId: number | string, draft?: RoundVO) => {
  const seq = ++selectionSeq;
  questionnaireLoading.value = true;
  const options: QuestionnaireVO[] = [];
  try {
    for (let pageNum = 1; ; pageNum++) {
      const res = await listQuestionnaire({ pageNum, pageSize: 100, projectId, status: '0' });
      if (seq !== selectionSeq) return;
      options.push(...res.rows);
      if (!res.rows.length || options.length >= res.total) break;
    }
    questionnaires.value = props.project
      ? options.filter((q) => q.latestVersionNo > 0 && q.status === '0' && String(q.projectId) === String(projectId))
      : options;
  } finally {
    if (seq === selectionSeq) questionnaireLoading.value = false;
  }
  if (draft) {
    questionnaireId.value = questionnaires.value.find((q) => String(q.questionnaireId) === String(draft.questionnaireId))?.questionnaireId;
    if (questionnaireId.value) await loadVersions(questionnaireId.value, draft.versionId);
  }
};

const resetSelection = () => {
  selectionSeq++;
  questionnaireLoading.value = false;
  questionnaireId.value = undefined;
  form.value.versionId = undefined;
  questionnaires.value = [];
  versions.value = [];
};

const handleProjectChange = () => {
  resetSelection();
  if (form.value.projectId) return loadQuestionnaires(form.value.projectId);
};

const handleQuestionnaireChange = () => {
  form.value.versionId = undefined;
  versions.value = [];
  if (questionnaireId.value) return loadVersions(questionnaireId.value);
};

const dateRange = computed<[string, string] | null>({
  get: () => (form.value.startDate && form.value.endDate ? [form.value.startDate, form.value.endDate] : null),
  set: (v) => {
    form.value.startDate = v?.[0] ?? '';
    form.value.endDate = v?.[1] ?? '';
  }
});

// ---- 列表
const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listRound(queryParams.value);
    roundList.value = res.rows;
    total.value = res.total;
  } finally {
    loading.value = false;
  }
};

const reset = () => {
  form.value = { ...initFormData };
  resetSelection();
  roundFormRef.value?.clearValidate();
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

const handleAdd = () => {
  reset();
  dialog.visible = true;
  dialog.title = '新增轮次';
  if (props.project) handleProjectChange();
  else searchProjects('');
};

const handleUpdate = async (row: RoundVO) => {
  reset();
  Object.assign(form.value, {
    roundId: row.roundId,
    projectId: row.projectId,
    roundName: row.roundName,
    startDate: row.startDate,
    endDate: row.endDate,
    admissionRequired: row.admissionRequired
  });
  dialog.visible = true;
  dialog.title = '修改轮次';
  if (props.project) return loadQuestionnaires(props.project.projectId, row);
  if (!projects.value.some((p) => String(p.projectId) === String(row.projectId))) {
    projects.value = [{ projectId: row.projectId, projectName: row.projectName }, ...projects.value];
  }
  await Promise.all([searchProjects(''), loadQuestionnaires(row.projectId, row)]);
};

const submitForm = () => {
  roundFormRef.value?.validate(async (valid: boolean) => {
    if (!valid) return;
    if (form.value.startDate > form.value.endDate) {
      proxy?.$modal.msgError('开始日期不能晚于结束日期');
      return;
    }
    if (form.value.roundId) await updateRound(form.value);
    else await addRound(form.value);
    proxy?.$modal.msgSuccess('操作成功');
    dialog.visible = false;
    if (props.project && !form.value.roundId) {
      queryParams.value.roundName = '';
      queryParams.value.status = '';
      queryParams.value.pageNum = 1;
    }
    await getList();
  });
};

const handleDelete = async (row: RoundVO) => {
  if (!(await ask(proxy?.$modal.confirm('是否确认删除轮次"' + row.roundName + '"？')))) return;
  await delRound(row.roundId);
  await getList();
  proxy?.$modal.msgSuccess('删除成功');
};

const handlePublish = async (row: RoundVO) => {
  if (!(await ask(proxy?.$modal.confirm('发布后将按名单生成 ' + row.storeCount + ' 个单店任务，名单与问卷版本不可再改（可增补门店）。确认发布轮次"' + row.roundName + '"吗？')))) return;
  await publishRound(row.roundId);
  await getList();
  proxy?.$modal.msgSuccess('发布成功');
};

const handleClosing = async (row: RoundVO) => {
  if (!(await ask(proxy?.$modal.confirm('确认将轮次"' + row.roundName + '"转入收尾吗？')))) return;
  await closingRound(row.roundId);
  await getList();
  proxy?.$modal.msgSuccess('已转入收尾');
};

const handleFinish = async (row: RoundVO) => {
  if (!(await ask(proxy?.$modal.confirm('完结要求全部任务已放行或已取消。确认完结轮次"' + row.roundName + '"吗？')))) return;
  try {
    await finishRound(row.roundId);
  } catch (e: any) {
    finishFail.lines = splitReasons(e?.message ?? String(e));
    finishFail.roundName = row.roundName;
    finishFail.visible = true;
    return;
  }
  await getList();
  proxy?.$modal.msgSuccess('已完结');
};

const finishFail = reactive({ visible: false, roundName: '', lines: [] as string[] });

// ---- 名单
const drawer = reactive({ visible: false, loading: false, round: undefined as RoundVO | undefined, list: [] as RoundStoreVO[] });
const storeIds = ref<Array<number | string>>([]);

const loadStores = async () => {
  if (!drawer.round) return;
  drawer.loading = true;
  try {
    const res = await listRoundStores(drawer.round.roundId);
    drawer.list = res.data ?? [];
  } finally {
    drawer.loading = false;
  }
};

const handleStores = async (row: RoundVO) => {
  drawer.round = row;
  drawer.list = [];
  storeIds.value = [];
  drawer.visible = true;
  await loadStores();
};

const handleDelStores = async (row?: RoundStoreVO) => {
  if (!drawer.round) return;
  if (!(await ask(proxy?.$modal.confirm('是否确认从名单中删除选中的门店？')))) return;
  await delRoundStores(drawer.round.roundId, row ? row.id : storeIds.value);
  await loadStores();
  await getList();
  proxy?.$modal.msgSuccess('删除成功');
};

// 导入
const importDialog = reactive({
  visible: false,
  uploading: false,
  mode: 'replace' as 'replace' | 'append',
  headers: globalHeaders(),
  url: '',
  result: null as null | { ok: boolean; successCount: number; failCount: number; msg: string; rows: RoundImportResult['rows'] }
});

const handleImport = () => {
  if (!drawer.round) return;
  importDialog.url = import.meta.env.VITE_APP_BASE_API + roundStoresImportUrl(drawer.round.roundId);
  importDialog.headers = globalHeaders();
  importDialog.mode = 'replace';
  importDialog.result = null;
  importDialog.visible = true;
};

const handleImportSuccess = (response: any, file: UploadFile) => {
  importDialog.uploading = false;
  uploadRef.value?.handleRemove(file);
  const result: Partial<RoundImportResult> = response?.data ?? {};
  const ok = response?.code === 200;
  importDialog.result = {
    ok,
    successCount: result.successCount ?? 0,
    failCount: result.failCount ?? 0,
    msg: String(response?.msg ?? ''),
    rows: result.rows ?? []
  };
  if (ok) {
    loadStores();
    getList();
  }
};

const handleImportError = (_err: Error, file: UploadFile) => {
  importDialog.uploading = false;
  uploadRef.value?.handleRemove(file);
  proxy?.$modal.msgError('导入失败');
};

// 手工选店
const stores = ref<StoreVO[]>([]);
const storeLoading = ref(false);
const addDialog = reactive({
  visible: false,
  submitting: false,
  items: [] as Array<{ storeId: number | string | undefined; basePrice: number | undefined }>
});

const searchStores = async (keyword = '') => {
  storeLoading.value = true;
  try {
    const res = await listStore({ pageNum: 1, pageSize: 30, storeName: keyword, status: '0' });
    const chosen = addDialog.items.map((i) => String(i.storeId));
    const kept = stores.value.filter((s) => chosen.includes(String(s.storeId)) && !res.rows.some((r) => r.storeId === s.storeId));
    stores.value = [...kept, ...res.rows];
  } finally {
    storeLoading.value = false;
  }
};

const handleAddStores = () => {
  addDialog.items = [{ storeId: undefined, basePrice: undefined }];
  addDialog.visible = true;
  searchStores('');
};

const submitAddStores = async () => {
  if (!drawer.round) return;
  const items = addDialog.items;
  if (items.some((i) => !i.storeId || i.basePrice === undefined || i.basePrice === null)) {
    proxy?.$modal.msgError('请为每一行选择门店并填写基准价');
    return;
  }
  const idSet = new Set(items.map((i) => String(i.storeId)));
  if (idSet.size !== items.length) {
    proxy?.$modal.msgError('同一门店不能重复选择');
    return;
  }
  addDialog.submitting = true;
  try {
    await addRoundStores(drawer.round.roundId, { items: items.map((i) => ({ storeId: i.storeId as number | string, basePrice: String(i.basePrice) })) });
    proxy?.$modal.msgSuccess('操作成功');
    addDialog.visible = false;
    await loadStores();
    await getList();
  } finally {
    addDialog.submitting = false;
  }
};

onMounted(() => {
  if (defaultTenant.value) return;
  getList();
  if (!props.project) searchFilterProjects();
});
</script>

<style scoped>
.filter-card { margin-bottom: var(--space-4, 16px); }
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-actions { padding: 16px 16px 0; }
.table-pagination { padding: 0 16px 16px; display: flex; justify-content: flex-end; }
.finish-reasons { margin: 0; padding-left: 20px; line-height: 1.8; }
.add-row { display: flex; gap: 8px; align-items: center; margin-bottom: 8px; }
</style>
