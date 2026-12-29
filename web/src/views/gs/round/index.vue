<template>
  <div class="list-page">
    <PageHeader v-if="defaultTenant" title="轮次" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_ROUND" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else-if="!embeddedActionsOnly">
      <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
        <SurfaceCard v-show="showSearch" class="filter-card">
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
              <el-button icon="Search" @click="handleQuery">搜索</el-button>
              <el-button @click="resetQuery">重置</el-button>
            </el-form-item>
          </el-form>
        </SurfaceCard>
      </transition>

      <SurfaceCard class="table-card">
        <PageHeader title="轮次" :total="total">
          <template #actions>
            <el-button v-if="canChooseVersion" v-hasPermi="['gs:round:add']" type="primary" icon="Plus" @click="handleAdd()">{{ project ? '创建轮次' : '新增' }}</el-button>
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </template>
        </PageHeader>
        <el-table v-loading="loading" border :data="roundList" :empty-text="project ? '当前项目下没有符合条件的轮次' : undefined">
          <el-table-column v-if="!project" label="项目" align="center" prop="projectName" show-overflow-tooltip />
          <el-table-column label="轮次名称" :min-width="project ? 140 : undefined" align="center" prop="roundName" show-overflow-tooltip />
          <el-table-column label="问卷版本" :min-width="project ? 170 : undefined" align="center" show-overflow-tooltip>
            <template #default="scope">{{ scope.row.questionnaireName }} v{{ scope.row.versionNo }} {{ scope.row.versionName }}</template>
          </el-table-column>
          <el-table-column v-if="project" label="门店与任务" align="center" width="156">
            <template #default="{ row }">{{ row.storeCount }} 家店 · {{ row.taskCount }} 个任务</template>
          </el-table-column>
          <el-table-column label="起止日期" align="center" width="200">
            <template #default="scope">{{ scope.row.startDate }} ~ {{ scope.row.endDate }}</template>
          </el-table-column>
          <el-table-column label="要求准入" align="center" min-width="110" show-overflow-tooltip>
            <template #default="scope">
              <template v-if="!scope.row.admissionRequired">否</template>
              <template v-else>是<div v-if="scope.row.examPaperName" class="exam-name">{{ scope.row.examPaperName }} v{{ scope.row.examVersionNo }}</div></template>
            </template>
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
          <el-table-column label="操作" :width="project ? 360 : 420" align="center" class-name="small-padding fixed-width" fixed="right">
            <template #default="scope">
              <el-button v-hasPermi="['gs:round:query']" link type="primary" @click="handleStores(scope.row)">名单</el-button>
              <slot name="actions" :round="scope.row" />
              <template v-if="scope.row.status === 'draft'">
                <el-button v-if="canChooseVersion" v-hasPermi="['gs:round:edit']" link type="primary" icon="Edit" @click="handleUpdate(scope.row)">修改</el-button>
                <el-button v-if="!project || project.status === '0'" v-hasPermi="['gs:round:publish']" link type="success" @click="handlePublish(scope.row)">发布</el-button>
                <el-button v-hasPermi="['gs:round:remove']" link type="danger" icon="Delete" @click="handleDelete(scope.row)">删除</el-button>
              </template>
              <el-button v-if="canChangeExam(scope.row)" v-hasPermi="['gs:round:edit']" link type="primary" @click="openChangeExam(scope.row)">换考试</el-button>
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
            <el-option v-for="v in versions" :key="v.versionId" :label="['v' + v.versionNo, v.versionName].filter(Boolean).join(' · ')" :value="v.versionId" />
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
          <el-switch v-model="form.admissionRequired" @change="handleAdmissionChange" />
        </el-form-item>
        <el-form-item v-if="form.admissionRequired" label="考试试卷" prop="examVersionId">
          <el-select v-model="form.examVersionId" placeholder="不选则由前台手工标记准入" clearable filterable :disabled="!form.projectId" style="width: 100%">
            <el-option v-for="o in examOptions" :key="String(o.versionId)" :label="o.paperName + ' v' + o.versionNo" :value="o.versionId" />
          </el-select>
          <div class="form-tip">不选则由前台手工标记准入。选了试卷，访问员考试通过后自动准入。</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="cancel">取 消</el-button>
          <el-button type="primary" @click="submitForm">确 定</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 换考试 -->
    <el-dialog v-model="changeExam.visible" :title="'换考试：' + changeExam.roundName" width="520px" append-to-body destroy-on-close>
      <el-select v-model="changeExam.versionId" placeholder="选择试卷版本，或不使用考试" clearable filterable :loading="changeExam.loading" style="width: 100%">
        <el-option v-for="o in changeExam.options" :key="String(o.versionId)" :label="o.paperName + ' v' + o.versionNo" :value="o.versionId" />
      </el-select>
      <div class="form-tip">已通过的不受影响，考到一半的按开考时的版本判分。清空选择表示不使用考试，之后由前台手工标记准入。</div>
      <template #footer>
        <el-button @click="changeExam.visible = false">取 消</el-button>
        <el-button type="primary" :loading="changeExam.submitting" @click="submitChangeExam">确 定</el-button>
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

    <RoundRoster
      v-if="rosterRound"
      :key="rosterRound.roundId"
      :round="rosterRound"
      @changed="refreshAfterChange"
      @closed="rosterRound = undefined"
    />
  </div>
</template>

<script setup name="GsRound" lang="ts">
import type { ProjectVO } from '@/api/gs/project/types';
import { checkPermi } from '@/utils/permission';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { listRound, listRoundProjectOptions, listRoundFormProjectOptions, addRound, updateRound, delRound, publishRound, closingRound, finishRound, listRoundExamOptions, changeRoundExam } from '@/api/gs/round';
import { RoundExamOptionVO, RoundForm, RoundQuery, RoundVO } from '@/api/gs/round/types';
import { useRemoteOptions } from '../common/remoteOptions';
import { listQuestionnaire, listQuestionnaireVersions } from '@/api/gs/questionnaire';
import { QuestionnaireVO, VersionVO } from '@/api/gs/questionnaire/types';
import RoundRoster from './RoundRoster.vue';
import { ask } from '../common/confirm';
import { BRAND_TENANT_TIP_ROUND, isDefaultTenant } from '../common/tenant';
import { splitReasons } from '../settlement/settlement';
import { ROUND_STATUS, roundStatusOptions, statusMeta } from './status';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const props = defineProps<{ project?: ProjectVO; embeddedActionsOnly?: boolean }>();
const emit = defineEmits<{ changed: [] }>();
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

const dialog = reactive<DialogOption>({ visible: false, title: '' });

const initFormData: RoundForm = {
  roundId: undefined,
  projectId: props.project?.projectId,
  roundName: '',
  versionId: undefined,
  startDate: '',
  endDate: '',
  admissionRequired: false,
  examVersionId: undefined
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
  // 新选问卷默认使用最新可用版本。编辑时保留原选择，已停用则要求重新选。
  form.value.versionId = versionId === undefined
    ? versions.value[0]?.versionId
    : versions.value.find((v) => String(v.versionId) === String(versionId))?.versionId;
};

const loadQuestionnaires = async (projectId: number | string, paperId?: number | string, versionId?: number | string) => {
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
  if (paperId !== undefined) {
    questionnaireId.value = questionnaires.value.find((q) => String(q.questionnaireId) === String(paperId))?.questionnaireId;
    if (questionnaireId.value) await loadVersions(questionnaireId.value, versionId);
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
  form.value.examVersionId = undefined;
  examOptions.value = [];
  if (form.value.projectId) {
    void loadExamOptions(form.value.projectId);
    return loadQuestionnaires(form.value.projectId);
  }
};

// ---- 考试试卷：只在要求准入时选，可以不选
const examOptions = ref<RoundExamOptionVO[]>([]);
let examSeq = 0;
const loadExamOptions = async (projectId: number | string, current?: RoundVO) => {
  const seq = ++examSeq;
  const list = (await listRoundExamOptions(projectId))?.data ?? [];
  if (seq !== examSeq) return;
  // 已选的试卷版本可能已停用，不在可选列表里，仍要回显
  if (current?.examVersionId && !list.some((o) => String(o.versionId) === String(current.examVersionId))) {
    list.unshift({ versionId: current.examVersionId, paperId: current.examPaperId ?? '', paperName: current.examPaperName ?? '当前试卷', versionNo: current.examVersionNo ?? 0 });
  }
  examOptions.value = list;
};

const handleAdmissionChange = (on: unknown) => {
  if (!on) form.value.examVersionId = undefined;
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
  if (defaultTenant.value || props.embeddedActionsOnly) return;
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
  examSeq++;
  examOptions.value = [];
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

const handleAdd = (paperId?: number | string) => {
  reset();
  dialog.visible = true;
  dialog.title = '新增轮次';
  if (props.project) {
    void loadExamOptions(props.project.projectId);
    return loadQuestionnaires(props.project.projectId, paperId);
  }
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
    admissionRequired: row.admissionRequired,
    examVersionId: row.admissionRequired ? row.examVersionId ?? undefined : undefined
  });
  dialog.visible = true;
  dialog.title = '修改轮次';
  void loadExamOptions(row.projectId, row);
  if (props.project) return loadQuestionnaires(props.project.projectId, row.questionnaireId, row.versionId);
  if (!projects.value.some((p) => String(p.projectId) === String(row.projectId))) {
    projects.value = [{ projectId: row.projectId, projectName: row.projectName }, ...projects.value];
  }
  await Promise.all([searchProjects(''), loadQuestionnaires(row.projectId, row.questionnaireId, row.versionId)]);
};

const submitForm = () => {
  roundFormRef.value?.validate(async (valid: boolean) => {
    if (!valid) return;
    if (form.value.startDate > form.value.endDate) {
      proxy?.$modal.msgError('开始日期不能晚于结束日期');
      return;
    }
    // 没开要求准入就不带考试；开了但没选，传 null 表示手工标记
    const payload: RoundForm = { ...form.value, examVersionId: form.value.admissionRequired ? form.value.examVersionId ?? null : null };
    if (form.value.roundId) await updateRound(payload);
    else await addRound(payload);
    proxy?.$modal.msgSuccess('操作成功');
    dialog.visible = false;
    if (props.project && !form.value.roundId) {
      queryParams.value.roundName = '';
      queryParams.value.status = '';
      queryParams.value.pageNum = 1;
    }
    await refreshAfterChange();
  });
};

const handleDelete = async (row: RoundVO) => {
  if (!(await ask(proxy?.$modal.confirm('是否确认删除轮次"' + row.roundName + '"？')))) return;
  await delRound(row.roundId);
  await refreshAfterChange();
  proxy?.$modal.msgSuccess('删除成功');
};

const handlePublish = async (row: RoundVO) => {
  if (!(await ask(proxy?.$modal.confirm('发布后将按名单生成 ' + row.storeCount + ' 个单店任务，名单仅可增补。本轮无人填写时，问卷发布新版会同步更新本轮。确认发布轮次"' + row.roundName + '"吗？')))) return;
  await publishRound(row.roundId);
  await refreshAfterChange();
  proxy?.$modal.msgSuccess('发布成功');
};

const handleClosing = async (row: RoundVO) => {
  if (!(await ask(proxy?.$modal.confirm('确认将轮次"' + row.roundName + '"转入收尾吗？')))) return;
  await closingRound(row.roundId);
  await refreshAfterChange();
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
  await refreshAfterChange();
  proxy?.$modal.msgSuccess('已完结');
};

const finishFail = reactive({ visible: false, roundName: '', lines: [] as string[] });

// ---- 换考试：执行中、收尾中且要求准入的轮次
const canChangeExam = (row: RoundVO) => row.admissionRequired && (row.status === 'running' || row.status === 'closing');
const changeExam = reactive({
  visible: false,
  loading: false,
  submitting: false,
  roundId: '' as number | string,
  roundName: '',
  versionId: undefined as number | string | undefined,
  options: [] as RoundExamOptionVO[]
});
const openChangeExam = async (row: RoundVO) => {
  Object.assign(changeExam, { visible: true, loading: true, roundId: row.roundId, roundName: row.roundName, versionId: row.examVersionId ?? undefined, options: [] });
  try {
    const list = (await listRoundExamOptions(row.projectId))?.data ?? [];
    if (row.examVersionId && !list.some((o) => String(o.versionId) === String(row.examVersionId))) {
      list.unshift({ versionId: row.examVersionId, paperId: row.examPaperId ?? '', paperName: row.examPaperName ?? '当前试卷', versionNo: row.examVersionNo ?? 0 });
    }
    changeExam.options = list;
  } finally {
    changeExam.loading = false;
  }
};
const submitChangeExam = async () => {
  changeExam.submitting = true;
  try {
    await changeRoundExam(changeExam.roundId, changeExam.versionId ?? null);
    changeExam.visible = false;
    proxy?.$modal.msgSuccess('已更换');
    await refreshAfterChange();
  } finally {
    changeExam.submitting = false;
  }
};

const rosterRound = ref<RoundVO>();

const belongsToProject = (row: RoundVO) => !props.project || String(row.projectId) === String(props.project.projectId);

const handleStores = (row: RoundVO) => {
  if (belongsToProject(row)) rosterRound.value = row;
};

const refreshAfterChange = async () => {
  emit('changed');
  await getList();
};

defineExpose({
  openCreate: (paperId?: number | string) => {
    if (!defaultTenant.value && canChooseVersion.value && checkPermi(['gs:round:add'])) return handleAdd(paperId);
  },
  openRoster: (row: RoundVO) => {
    if (!defaultTenant.value && checkPermi(['gs:round:query'])) handleStores(row);
  },
  openEdit: (row: RoundVO) => {
    if (!defaultTenant.value && belongsToProject(row) && row.status === 'draft' && canChooseVersion.value && checkPermi(['gs:round:edit']))
      return handleUpdate(row);
  },
  publish: (row: RoundVO) => {
    if (
      !defaultTenant.value &&
      belongsToProject(row) &&
      row.status === 'draft' &&
      (!props.project || props.project.status === '0') &&
      checkPermi(['gs:round:publish'])
    )
      return handlePublish(row);
  },
  closeRound: (row: RoundVO) => {
    if (!defaultTenant.value && belongsToProject(row) && row.status === 'running' && checkPermi(['gs:round:status'])) return handleClosing(row);
  },
  finishRound: (row: RoundVO) => {
    if (!defaultTenant.value && belongsToProject(row) && row.status === 'closing' && checkPermi(['gs:round:status'])) return handleFinish(row);
  },
  removeRound: (row: RoundVO) => {
    if (!defaultTenant.value && belongsToProject(row) && row.status === 'draft' && checkPermi(['gs:round:remove'])) return handleDelete(row);
  },
  openChangeExam: (row: RoundVO) => {
    if (!defaultTenant.value && belongsToProject(row) && canChangeExam(row) && checkPermi(['gs:round:edit'])) return openChangeExam(row);
  }
});

onMounted(() => {
  if (defaultTenant.value || props.embeddedActionsOnly) return;
  getList();
  if (!props.project) searchFilterProjects();
});
</script>

<style scoped>
.exam-name { color: var(--text-muted); font-size: 12px; }
.form-tip { color: var(--text-muted); font-size: 12px; line-height: 1.5; margin-top: 4px; }
.finish-reasons { margin: 0; padding-left: 20px; line-height: 1.8; }
</style>
