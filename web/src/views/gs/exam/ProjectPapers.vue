<template>
  <div class="project-papers">
    <el-alert v-if="readonly" type="info" show-icon :closable="false" class="mb-2" title="项目已归档，试卷只能查看" />
    <template v-if="editor.visible">
      <PaperEditor ref="editorRef" scope="project" :paper-id="editor.paperId" :project-name="project.projectName" :readonly="readonly" @close="editor.visible = false" @changed="getList" />
    </template>
    <template v-else-if="records.visible">
      <div class="records-header">
        <el-button link @click="records.visible = false"><span class="i-solar-alt-arrow-left-linear" aria-hidden="true" /> 返回试卷列表</el-button>
        <h2>{{ records.name }}</h2>
        <span class="hint">{{ records.latestVersionNo > 0 ? '最新发布 v' + records.latestVersionNo : '未发布' }}</span>
        <span class="project-name">{{ project.projectName }}</span>
      </div>
      <PaperRecords scope="project" :paper-id="records.paperId" :project-id="project.projectId" :latest-version-no="records.latestVersionNo" :readonly="readonly" />
    </template>
    <template v-else>
      <PageHeader title="项目试卷" :total="papers.length" unit="份" subtitle="已选用试卷的轮次沿用原版本，发布新版或停用均不影响。">
        <template #actions>
          <el-button @click="getList"><span class="i-solar-refresh-linear" aria-hidden="true" /> 刷新</el-button>
          <el-button v-if="canEdit" v-hasPermi="['gs:exam:edit']" type="primary" @click="openCreate"><span class="i-solar-add-circle-linear" aria-hidden="true" /> 新建试卷</el-button>
        </template>
      </PageHeader>
      <el-table v-loading="loading" :data="papers" empty-text="还没有试卷，可以先新建一份">
        <el-table-column label="试卷名称" min-width="260">
          <template #default="{ row }">
            <strong class="paper-name">{{ row.paperName }}</strong>
            <div class="hint">
              <template v-if="row.latestVersionNo <= 0">草稿 · </template>
              及格线 {{ row.passRate }}% · {{ row.maxAttempts ? '最多 ' + row.maxAttempts + ' 次' : '次数不限' }} · {{ row.reusePassed ? '同版本通过可免考' : '不免考' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="启用状态" width="100">
          <template #default="{ row }"><el-tag :type="row.status === '0' ? 'success' : 'info'">{{ row.status === '0' ? '已启用' : '已停用' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="最新发布" min-width="150">
          <template #default="{ row }">
            <span>{{ row.latestVersionNo > 0 ? 'v' + row.latestVersionNo : '未发布' }}</span>
            <div v-if="row.latestVersionNo > 0 && row.changed" class="unpublished">有未发布修改</div>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="170"><template #default="{ row }">{{ parseTime(row.updateTime) }}</template></el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button link type="primary" @click="openEditor(row)">{{ canEdit ? '编辑' : '查看' }}</el-button>
              <el-button link type="primary" @click="openRecords(row)">记录与统计</el-button>
              <el-dropdown v-if="canEdit || canPublish">
                <el-button link type="primary">更多 <span class="i-solar-alt-arrow-down-linear" aria-hidden="true" /></el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item v-if="canEdit" @click="openCopy(row)">复制</el-dropdown-item>
                    <el-dropdown-item v-if="canPublish" @click="toggleStatus(row)">{{ row.status === '0' ? '停用' : '启用' }}</el-dropdown-item>
                    <el-dropdown-item v-if="canEdit && row.latestVersionNo <= 0" divided class="danger-action" @click="handleDelete(row)">删除</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <el-dialog v-model="createVisible" title="新建试卷" width="460px" append-to-body>
      <el-input v-model="createName" maxlength="100" show-word-limit placeholder="请输入试卷名称" @keyup.enter="submitCreate" />
      <template #footer>
        <el-button @click="createVisible = false">取 消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">确 定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="copy.visible" title="复制试卷" width="500px" append-to-body>
      <el-form label-width="90px">
        <el-form-item label="新试卷名称"><el-input v-model="copy.name" maxlength="100" show-word-limit /></el-form-item>
        <el-form-item label="复制到项目">
          <el-select
            v-model="copy.projectId"
            filterable
            remote
            reserve-keyword
            :remote-method="searchProjects"
            :loading="projectLoading"
            :disabled="!canListProject"
            style="width: 100%"
          >
            <el-option v-for="p in projectOptions" :key="String(p.projectId)" :label="p.projectName" :value="p.projectId" />
          </el-select>
          <div class="hint">默认复制到本项目，也可以选本品牌下的其他项目。复制出来是未发布的草稿，题目和材料一起带过去。</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="copy.visible = false">取 消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCopy">确 定</el-button>
      </template>
    </el-dialog>

  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import modal from '@/plugins/modal';
import PageHeader from '@/components/common/PageHeader.vue';
import { parseTime } from '@/utils/ruoyi';
import { checkPermi } from '@/utils/permission';
import { addExamPaper, copyExamPaper, delExamPaper, listExamPapers, updateExamPaperStatus } from '@/api/gs/exam';
import type { ExamPaperVO } from '@/api/gs/exam/types';
import { listProject } from '@/api/gs/project';
import type { ProjectVO } from '@/api/gs/project/types';
import { ask } from '../common/confirm';
import PaperEditor from './PaperEditor.vue';
import PaperRecords from './PaperRecords.vue';

const props = defineProps<{ project: ProjectVO }>();
const emit = defineEmits<{ changed: [] }>();

const readonly = computed(() => props.project.status !== '0');
const canEdit = computed(() => !readonly.value && checkPermi(['gs:exam:edit']));
const canPublish = computed(() => !readonly.value && checkPermi(['gs:exam:publish']));
const canListProject = computed(() => checkPermi(['gs:project:list']));

const loading = ref(false);
const submitting = ref(false);
const papers = ref<ExamPaperVO[]>([]);

const getList = async () => {
  loading.value = true;
  try {
    papers.value = (await listExamPapers('project', props.project.projectId)).data ?? [];
  } finally {
    loading.value = false;
  }
};

// ---- 新建
const createVisible = ref(false);
const createName = ref('');
const openCreate = () => {
  createName.value = '';
  createVisible.value = true;
};
const submitCreate = async () => {
  const name = createName.value.trim();
  if (!name) return modal.msgError('试卷名称不能为空');
  submitting.value = true;
  try {
    const res = await addExamPaper({ projectId: props.project.projectId, paperName: name });
    createVisible.value = false;
    modal.msgSuccess('已新建，请继续编辑题目');
    await getList();
    emit('changed');
    const created = papers.value.find((p) => String(p.paperId) === String(res.data));
    if (created) openEditor(created);
  } finally {
    submitting.value = false;
  }
};

// ---- 复制
const copy = reactive({ visible: false, paperId: '' as number | string, name: '', projectId: '' as number | string });
const projectOptions = ref<{ projectId: number | string; projectName: string }[]>([]);
const projectLoading = ref(false);
const searchProjects = async (keyword = '') => {
  if (!canListProject.value) return;
  projectLoading.value = true;
  try {
    const res = await listProject({ pageNum: 1, pageSize: 30, projectName: keyword, status: '0' });
    const rows = res.rows.map((p) => ({ projectId: p.projectId, projectName: p.projectName }));
    if (!rows.some((p) => String(p.projectId) === String(copy.projectId))) {
      rows.unshift({ projectId: props.project.projectId, projectName: props.project.projectName });
    }
    projectOptions.value = rows;
  } finally {
    projectLoading.value = false;
  }
};
const openCopy = (row: ExamPaperVO) => {
  Object.assign(copy, { visible: true, paperId: row.paperId, name: row.paperName + '（副本）', projectId: props.project.projectId });
  projectOptions.value = [{ projectId: props.project.projectId, projectName: props.project.projectName }];
  void searchProjects('');
};
const submitCopy = async () => {
  const name = copy.name.trim();
  if (!name) return modal.msgError('试卷名称不能为空');
  submitting.value = true;
  try {
    await copyExamPaper(copy.paperId, { projectId: copy.projectId, paperName: name });
    copy.visible = false;
    const same = String(copy.projectId) === String(props.project.projectId);
    modal.msgSuccess(same ? '已复制' : '已复制到所选项目');
    if (same) await getList();
    emit('changed');
  } finally {
    submitting.value = false;
  }
};

// ---- 启停、删除
const toggleStatus = async (row: ExamPaperVO) => {
  const enable = row.status !== '0';
  const tip = enable ? '启用后，新轮次可以选用这份试卷。' : '停用后，新轮次不能再选用这份试卷，已选用的轮次不受影响。';
  if (!(await ask(modal.confirm(tip + '确认' + (enable ? '启用' : '停用') + '“' + row.paperName + '”吗？')))) return;
  await updateExamPaperStatus('project', row.paperId, enable ? '0' : '1');
  modal.msgSuccess(enable ? '已启用' : '已停用');
  await getList();
  emit('changed');
};

const handleDelete = async (row: ExamPaperVO) => {
  if (!(await ask(modal.confirm('确认删除未发布的试卷“' + row.paperName + '”吗？删除后不能恢复。')))) return;
  await delExamPaper(row.paperId);
  modal.msgSuccess('已删除');
  await getList();
  emit('changed');
};

// ---- 编辑与记录
const editorRef = ref<InstanceType<typeof PaperEditor>>();
const editor = reactive({ visible: false, paperId: '' as number | string });
const openEditor = (row: ExamPaperVO) => {
  Object.assign(editor, { visible: true, paperId: row.paperId });
};

const records = reactive({ visible: false, paperId: '' as number | string, name: '', latestVersionNo: 0 });
const openRecords = (row: ExamPaperVO) => {
  Object.assign(records, { visible: true, paperId: row.paperId, name: row.paperName, latestVersionNo: row.latestVersionNo });
};

onMounted(getList);

defineExpose({ confirmLeave: async () => !editor.visible || !editorRef.value || editorRef.value.confirmLeave() });
</script>

<style scoped>
.hint { color: var(--text-muted); font-size: var(--fs-meta); line-height: var(--lh-meta); margin-top: var(--space-1); }
.records-header { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-3); padding-bottom: var(--space-3); border-bottom: 1px solid var(--el-border-color-lighter); }
.records-header h2 { margin: 0; font-size: var(--fs-page-title); overflow-wrap: anywhere; }
.project-name { margin-inline-start: auto; color: var(--text-muted); font-size: var(--fs-meta); }
.paper-name { overflow-wrap: anywhere; }
.unpublished { color: var(--el-color-warning); font-size: var(--fs-meta); }
.row-actions { display: flex; align-items: center; gap: var(--space-2); }
.row-actions :deep(.el-button + .el-button) { margin-inline-start: 0; }
.danger-action { color: var(--el-color-danger); }
</style>
