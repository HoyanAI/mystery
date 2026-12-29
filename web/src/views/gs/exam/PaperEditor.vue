<template>
  <div v-loading="loading" class="paper-editor">
    <el-empty v-if="!paper && !loading" description="试卷不存在或没有查看权限" />
    <template v-else-if="paper">
      <div class="editor-bar">
        <div class="editor-title">
          <el-button v-if="!hideClose" link @click="handleClose"><span class="i-solar-alt-arrow-left-linear" aria-hidden="true" /> {{ scope === 'global' ? '返回考试记录' : '返回试卷列表' }}</el-button>
          <strong>{{ form.paperName || '未命名试卷' }}</strong>
          <el-tag size="small" :type="paper.status === '0' ? 'success' : 'info'">{{ paper.status === '0' ? '启用' : '停用' }}</el-tag>
          <el-tag size="small" type="info">
            {{ paper.latestVersionNo > 0 ? 'v' + paper.latestVersionNo : '未发布' }}
          </el-tag>
          <el-tag v-if="dirty" size="small" type="warning">有未保存的修改</el-tag>
          <el-tag v-else-if="paper.changed" size="small" type="warning">有未发布的修改</el-tag>
        </div>
        <div class="editor-actions">
          <el-button v-if="canEdit" type="primary" :loading="saving" :disabled="!dirty" @click="saveDraft()">保存草稿</el-button>
          <el-button @click="previewVisible = true">预览</el-button>
          <el-button v-if="canPublish" :loading="publishing" @click="handlePublish">发布</el-button>
          <el-button v-if="paper.latestVersionNo > 0" @click="openVersions">历史版本</el-button>

        </div>
      </div>
      <div class="editor-summary">
        <span><strong>{{ scope === 'project' ? '项目考试' : '通识考试' }}</strong><template v-if="projectName"> · {{ projectName }}</template></span>
        <span>{{ form.questions.length }} 题</span><span>总分 <strong>{{ totalScore }}</strong></span>
        <span>及格线 <strong>{{ form.passRate }}%</strong></span><span>{{ form.maxAttempts ? '最多 ' + form.maxAttempts + ' 次' : '次数不限' }}</span>
        <span v-if="scope === 'project'">{{ form.reusePassed ? '同版本通过可免考' : '不免考' }} · 已绑定轮次沿用原版本</span>
        <div class="summary-actions">
          <el-button link type="primary" :aria-expanded="settingsVisible" @click="settingsVisible = !settingsVisible"><span class="i-solar-settings-linear" aria-hidden="true" /> 考试设置</el-button>
          <el-button link type="primary" :aria-expanded="materialsVisible" @click="materialsVisible = !materialsVisible"><span class="i-solar-paperclip-linear" aria-hidden="true" /> 培训材料（{{ form.materials.length }}）<template v-if="uploads.some((u) => !u.error)"> · 上传中</template></el-button>
        </div>
      </div>
      <el-alert v-if="!canEdit" type="info" show-icon :closable="false" class="mb-2" title="当前只能查看，不能修改试卷" />

      <SurfaceCard v-show="settingsVisible" tier="low" class="section">
        <h3>基本设置</h3>
        <el-form label-width="110px" :disabled="!canEdit">
          <el-form-item label="试卷名称" required>
            <el-input v-model="form.paperName" maxlength="100" show-word-limit placeholder="请输入试卷名称" style="max-width: 420px" />
          </el-form-item>
          <el-form-item label="及格线（%）">
            <el-input-number v-model="form.passRate" :min="1" :max="100" :step="5" :precision="0" />
            <span class="hint">得分占满分的比例达到此值才算通过，100 表示必须全对</span>
          </el-form-item>
          <el-form-item label="最多考几次">
            <el-input-number v-model="form.maxAttempts" :min="0" :max="99" :precision="0" />
            <span class="hint">0 表示不限次数</span>
          </el-form-item>
          <el-form-item label="题目乱序">
            <el-switch v-model="form.shuffle" />
            <span class="hint">每个人看到的题目顺序不同，随发布的版本生效</span>
          </el-form-item>
          <el-form-item v-if="scope === 'project'" label="免考">
            <el-switch v-model="form.reusePassed" />
            <span class="hint">同版本通过后，本项目后续轮次免考</span>
          </el-form-item>
        </el-form>
      </SurfaceCard>

      <SurfaceCard v-show="materialsVisible" tier="low" class="section">
        <div class="section-head">
          <h3>培训材料（{{ form.materials.length }}/{{ MAX_MATERIALS }}）</h3>
          <el-upload
            v-if="canEdit"
            :show-file-list="false"
            accept=".pdf,.mp4"
            :disabled="form.materials.length + uploads.length >= MAX_MATERIALS"
            :http-request="() => undefined"
            :before-upload="startUpload"
          >
            <el-button :disabled="form.materials.length + uploads.length >= MAX_MATERIALS"><span class="i-solar-upload-linear" aria-hidden="true" /> 上传材料</el-button>
          </el-upload>
        </div>
        <p class="hint block">支持 PDF（不超过 100MB）和 MP4 视频（不超过 1GB）。访问员每份都打开过才能开考，重考不用再看。上传后需要保存草稿才会挂到试卷上。</p>
        <div v-for="u in uploads" :key="u.id" class="upload-row">
          <span class="upload-name">{{ u.name }}</span>
          <el-progress :percentage="u.percent" :status="u.error ? 'exception' : undefined" class="upload-bar" />
          <span v-if="u.error" class="upload-error">{{ u.error }}</span>
          <el-button v-if="!u.error" link type="danger" @click="u.abort.abort()">取消</el-button>
          <el-button v-else link type="primary" @click="dismissUpload(u.id)">知道了</el-button>
        </div>
        <el-table v-if="form.materials.length" :data="form.materials" border row-key="materialId" class="mt-2">
          <el-table-column label="顺序" width="70" align="center">
            <template #default="{ $index }">{{ $index + 1 }}</template>
          </el-table-column>
          <el-table-column label="标题（取自文件名）" prop="title" min-width="180" show-overflow-tooltip />
          <el-table-column label="类型" width="90" align="center">
            <template #default="{ row }">{{ row.kind === 'video' ? '视频' : 'PDF' }}</template>
          </el-table-column>
          <el-table-column label="大小" width="100" align="center">
            <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="230" align="center">
            <template #default="{ row, $index }">
              <el-button link type="primary" @click="openMaterial(row)">预览</el-button>
              <template v-if="canEdit">
                <el-button link type="primary" :disabled="$index === 0" @click="moveMaterial($index, -1)">上移</el-button>
                <el-button link type="primary" :disabled="$index === form.materials.length - 1" @click="moveMaterial($index, 1)">下移</el-button>
                <el-button link type="danger" @click="form.materials.splice($index, 1)">移除</el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
        <p v-else-if="!uploads.length" class="hint block">还没有培训材料，可以不传。</p>
      </SurfaceCard>

      <div class="question-workspace">
        <SurfaceCard tier="lowest" class="question-outline">
          <div class="section-head">
            <h3>题目大纲</h3>
            <template v-if="canEdit">
              <el-dropdown @command="(k: QuestionKind) => addQuestion(k)">
                <el-button link type="primary"><span class="i-solar-add-circle-linear" aria-hidden="true" /> 新增题目</el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="single">单选题</el-dropdown-item>
                    <el-dropdown-item command="multi">多选题</el-dropdown-item>
                    <el-dropdown-item command="judge">判断题</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </template>
          </div>
          <el-input v-model="questionSearch" placeholder="搜索题号或题干" clearable aria-label="搜索题号或题干">
            <template #prefix><span class="i-solar-magnifer-linear" aria-hidden="true" /></template>
          </el-input>
          <div class="question-list">
            <el-empty v-if="!filteredQuestions.length" :description="form.questions.length ? '没有匹配的题目' : '暂无题目'" :image-size="48" />
            <button v-for="item in filteredQuestions" :key="item.q.key" type="button" class="outline-item" :class="{ selected: item.q.key === selectedQuestion?.key }" :aria-pressed="item.q.key === selectedQuestion?.key" @click="selectedKey = item.q.key">
              <span class="outline-no">{{ String(item.i + 1).padStart(2, '0') }}</span>
              <span>{{ item.q.title || '未填写题干' }}</span>
            </button>
          </div>
          <div v-if="canEdit" class="outline-footer">
            <el-upload :show-file-list="false" accept=".xlsx,.xls" :http-request="() => undefined" :before-upload="importExcel">
              <el-button link type="primary" :loading="importing"><span class="i-solar-upload-linear" aria-hidden="true" /> Excel 导题</el-button>
            </el-upload>
            <el-button link @click="downloadTemplate"><span class="i-solar-download-linear" aria-hidden="true" /> 下载模板</el-button>
          </div>
        </SurfaceCard>
        <SurfaceCard tier="lowest" class="question-panel">
          <el-empty v-if="!selectedQuestion" description="还没有题目，可以新增或用 Excel 导入" :image-size="80" />
          <template v-for="{ q, i } in activeQuestions" :key="q.key">
            <div class="question-head">
              <div class="question-title">
                <strong>第 {{ i + 1 }} 题 · {{ KIND_LABEL[q.kind] }}题</strong>
                <span>分值</span>
                <el-input-number v-model="q.score" :min="1" :max="100" :precision="0" :disabled="!canEdit" />
              </div>
              <span v-if="canEdit" class="question-tools">
                <el-button link type="primary" :disabled="i === 0" @click="moveQuestion(form.questions, i, -1)">上移</el-button>
                <el-button link type="primary" :disabled="i === form.questions.length - 1" @click="moveQuestion(form.questions, i, 1)">下移</el-button>
                <el-button link type="primary" @click="copyQuestion(i)">复制</el-button>
                <el-button link type="danger" @click="deleteQuestion(i)">删除</el-button>
              </span>
            </div>
            <label class="field-label">题干</label>
            <el-input v-model="q.title" type="textarea" :rows="2" maxlength="1000" show-word-limit placeholder="题干" :disabled="!canEdit" />
            <div class="field-label answer-label"><span>选项与答案</span><span class="hint">{{ q.kind === 'multi' ? '勾选所有正确选项，全部选对才得分' : '选中正确选项' }}</span><strong v-if="q.answer.length">正确答案 {{ q.options.map((o, index) => q.answer.includes(o.value) ? optionLetter(index) : '').filter(Boolean).join('、') }}</strong></div>
            <div class="options">
              <div v-for="(o, oi) in q.options" :key="o.value" class="option-row">
                <el-checkbox
                  v-if="q.kind === 'multi'"
                  :model-value="q.answer.includes(o.value)"
                  :disabled="!canEdit"
                  @change="(v: any) => toggleAnswer(q, o.value, !!v)"
                />
                <el-radio
                  v-else
                  :model-value="q.answer[0]"
                  :value="o.value"
                  :disabled="!canEdit"
                  class="option-radio"
                  @change="toggleAnswer(q, o.value, true)"
                ><span /></el-radio>
                <span class="option-letter">{{ optionLetter(oi) }}</span>
                <el-input v-model="o.label" maxlength="500" placeholder="选项内容" :disabled="!canEdit || q.kind === 'judge'" />
                <el-button v-if="canEdit && q.kind !== 'judge'" link type="danger" :disabled="q.options.length <= 2" @click="removeOption(q, oi)">删除</el-button>
              </div>
              <el-button v-if="canEdit && q.kind !== 'judge'" link type="primary" :disabled="q.options.length >= MAX_OPTIONS" @click="addOption(q)"><span class="i-solar-add-circle-linear" aria-hidden="true" /> 添加选项</el-button>

            </div>
            <div class="field-label">答案解析 <span class="hint">选填，访问员通过考试后可见</span></div>
            <el-input v-model="q.analysis" type="textarea" :rows="2" maxlength="2000" show-word-limit placeholder="答案解析" :disabled="!canEdit" />

          </template>
        </SurfaceCard>
      </div>
    </template>

    <!-- 预览：访问员视角，不显示答案 -->
    <el-dialog v-model="previewVisible" title="预览（访问员看到的样子）" width="640px" append-to-body>
      <p class="hint block">共 {{ form.questions.length }} 题，及格线 {{ form.passRate }}%{{ form.shuffle ? '，题目顺序随机' : '' }}。</p>
      <el-empty v-if="!form.questions.length" description="还没有题目" :image-size="60" />
      <div v-for="(q, i) in form.questions" :key="q.key" class="preview-q">
        <div class="preview-title">{{ i + 1 }}. [{{ KIND_LABEL[q.kind] }}] {{ q.title }}</div>
        <div v-for="(o, oi) in q.options" :key="o.value" class="preview-o">{{ optionLetter(oi) }}. {{ o.label }}</div>
      </div>
      <template #footer><el-button type="primary" @click="previewVisible = false">关闭</el-button></template>
    </el-dialog>

    <el-dialog v-model="versionsVisible" title="历史版本" width="720px" append-to-body>
      <el-table v-loading="versionsLoading" :data="versions" border>
        <el-table-column label="版本" width="80" align="center"><template #default="{ row }">v{{ row.versionNo }}</template></el-table-column>
        <el-table-column label="题数" prop="questionCount" width="70" align="center" />
        <el-table-column label="材料数" prop="materialCount" width="80" align="center" />
        <el-table-column label="及格线" width="80" align="center"><template #default="{ row }">{{ row.passRate }}%</template></el-table-column>
        <el-table-column label="次数" width="80" align="center"><template #default="{ row }">{{ row.maxAttempts || '不限' }}</template></el-table-column>
        <el-table-column label="乱序" width="70" align="center"><template #default="{ row }">{{ row.shuffle ? '是' : '否' }}</template></el-table-column>
        <el-table-column label="发布时间" min-width="160" align="center"><template #default="{ row }">{{ parseTime(row.publishedTime) }}</template></el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog v-model="problem.visible" :title="problem.title" width="600px" append-to-body>
      <el-alert :title="problem.hint" type="warning" show-icon :closable="false" class="mb-2" />
      <ol class="problem-lines">
        <li v-for="(line, i) in problem.lines" :key="i">{{ line }}</li>
      </ol>
      <template #footer><el-button type="primary" @click="problem.visible = false">知道了</el-button></template>
    </el-dialog>

    <el-dialog v-model="viewer.visible" :title="viewer.title" width="900px" append-to-body destroy-on-close @closed="closeViewer">
      <div v-loading="viewer.loading" class="viewer">
        <video v-if="viewer.kind === 'video' && viewer.src" :src="viewer.src" controls class="viewer-media" />
        <iframe v-else-if="viewer.src" :src="viewer.src" class="viewer-media" title="材料预览" />
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import modal from '@/plugins/modal';
import { download } from '@/utils/request';
import { parseTime } from '@/utils/ruoyi';
import { checkPermi } from '@/utils/permission';
import {
  examImportTemplatePath, fetchExamBlob, getExamMaterialUrl, getExamPaper, importExamQuestions, listExamVersions, publishExamPaper, saveExamDraft
} from '@/api/gs/exam';
import type { ExamMaterialVO, ExamPaperVO, ExamQuestion, ExamScope, ExamVersionVO, QuestionKind } from '@/api/gs/exam/types';
import { ask } from '../common/confirm';
import { examPerm } from './permissions';
import {
  KIND_LABEL, MAX_MATERIALS, MAX_OPTIONS, MAX_QUESTIONS, addOption, appendImported, checkQuestions, duplicateQuestion, moveQuestion,
  newQuestion, optionLetter, removeOption, splitLines, toggleAnswer
} from './questions';
import { checkMaterialFile, uploadMaterial } from './materialUpload';

const props = defineProps<{ scope: ExamScope; paperId: number | string; readonly?: boolean; hideClose?: boolean; projectName?: string }>();
const emit = defineEmits<{ close: []; changed: [] }>();

const canEdit = computed(() => !props.readonly && checkPermi([examPerm(props.scope, 'edit')]));
const canPublish = computed(() => !props.readonly && checkPermi([examPerm(props.scope, 'publish')]));

const settingsVisible = ref(false);
const materialsVisible = ref(false);
const questionSearch = ref('');
const selectedKey = ref('');
const loading = ref(false);
const saving = ref(false);
const publishing = ref(false);
const importing = ref(false);
const paper = ref<ExamPaperVO>();
const form = reactive({
  paperName: '',
  passRate: 100,
  maxAttempts: 0,
  shuffle: false,
  reusePassed: false,
  questions: [] as ExamQuestion[],
  materials: [] as ExamMaterialVO[]
});

const selectedQuestion = computed(() => form.questions.find((q) => q.key === selectedKey.value) ?? form.questions[0]);
const activeQuestions = computed(() => selectedQuestion.value ? [{ q: selectedQuestion.value, i: form.questions.indexOf(selectedQuestion.value) }] : []);
const filteredQuestions = computed(() => {
  const keyword = questionSearch.value.trim().toLowerCase();
  return form.questions.map((q, i) => ({ q, i })).filter(({ q, i }) =>
    !keyword || q.title.toLowerCase().includes(keyword) || String(i + 1) === keyword || String(i + 1).padStart(2, '0') === keyword
  );
});

const snapshot = () => JSON.stringify([
  form.paperName, form.passRate, form.maxAttempts, form.shuffle, form.reusePassed, form.questions,
  form.materials.map((m) => m.materialId)
]);
const saved = ref('');
const dirty = computed(() => !!paper.value && snapshot() !== saved.value);
const totalScore = computed(() => form.questions.reduce((sum, q) => sum + (Number(q.score) || 0), 0));

const load = async () => {
  loading.value = true;
  try {
    const res = await getExamPaper(props.scope, props.paperId);
    paper.value = res.data;
    Object.assign(form, {
      paperName: res.data.paperName,
      passRate: res.data.passRate,
      maxAttempts: res.data.maxAttempts,
      shuffle: !!res.data.shuffle,
      reusePassed: !!res.data.reusePassed,
      questions: JSON.parse(JSON.stringify(res.data.questions ?? [])),
      materials: JSON.parse(JSON.stringify(res.data.materials ?? []))
    });
    saved.value = snapshot();
    if (!form.questions.some((q) => q.key === selectedKey.value)) selectedKey.value = form.questions[0]?.key ?? '';
  } finally {
    loading.value = false;
  }
};

// ---- 题目
const addQuestion = (kind: QuestionKind) => {
  if (form.questions.length >= MAX_QUESTIONS) return modal.msgWarning('一份试卷最多 ' + MAX_QUESTIONS + ' 题');
  const q = newQuestion(kind, form.questions);
  form.questions.push(q);
  selectedKey.value = q.key;
  questionSearch.value = '';
};
const copyQuestion = (i: number) => {
  if (form.questions.length >= MAX_QUESTIONS) return modal.msgWarning('一份试卷最多 ' + MAX_QUESTIONS + ' 题');
  duplicateQuestion(form.questions, i);
  selectedKey.value = form.questions[i + 1].key;
  questionSearch.value = '';
};

const deleteQuestion = (i: number) => {
  form.questions.splice(i, 1);
  selectedKey.value = (form.questions[i] ?? form.questions[i - 1])?.key ?? '';
};

const problem = reactive({ visible: false, title: '', hint: '', lines: [] as string[] });
const showProblems = (title: string, hint: string, msg: string | string[]) => {
  problem.title = title;
  problem.hint = hint;
  problem.lines = Array.isArray(msg) ? msg : splitLines(msg);
  problem.visible = true;
};

const downloadTemplate = () => download(examImportTemplatePath(props.scope), {}, '考试题目导入模板.xlsx');

// 解析后追加到末尾，不直接保存
const importExcel = async (file: File) => {
  importing.value = true;
  try {
    const res = await importExamQuestions(props.scope, file);
    const list = res.data ?? [];
    if (!appendImported(form.questions, list)) {
      showProblems('无法导入', '导入后超过题数上限，未追加任何题目', '一份试卷最多 ' + MAX_QUESTIONS + ' 题，当前 ' + form.questions.length + ' 题，导入文件有 ' + list.length + ' 题');
    } else {
      if (list.length) {
        selectedKey.value = form.questions[form.questions.length - list.length].key;
        questionSearch.value = '';
      }
      modal.msgSuccess('已追加 ' + list.length + ' 题到末尾，确认后请保存草稿');
    }
  } catch (e: any) {
    showProblems('导入失败', '文件没有导入，请按下面的提示修改后重新上传', e?.message ?? String(e));
  } finally {
    importing.value = false;
  }
  return false;
};

// ---- 保存与发布
const saveDraft = async (silent = false): Promise<boolean> => {
  if (!paper.value) return false;
  if (!form.paperName.trim()) {
    modal.msgError('试卷名称不能为空');
    return false;
  }
  saving.value = true;
  // 以发出时的内容为准，保存期间的新改动仍算未保存
  const sent = snapshot();
  try {
    await saveExamDraft(props.scope, props.paperId, {
      paperName: form.paperName.trim(),
      questions: form.questions,
      materialIds: form.materials.map((m) => m.materialId),
      passRate: form.passRate,
      maxAttempts: form.maxAttempts,
      shuffle: form.shuffle,
      reusePassed: props.scope === 'project' && form.reusePassed
    });
    saved.value = sent;
    // 只刷新状态标签，不覆盖正在编辑的内容；发布前的自动保存随后会整体重新加载
    if (!silent) paper.value = (await getExamPaper(props.scope, props.paperId)).data;
    if (!silent) modal.msgSuccess('草稿已保存');
    emit('changed');
    return true;
  } catch {
    return false;
  } finally {
    saving.value = false;
  }
};

const handlePublish = async () => {
  if (!paper.value) return;
  const local = checkQuestions(form.questions);
  if (local.length) return showProblems('暂时无法发布', '以下问题需要先处理', local);
  const hint = dirty.value ? '有未保存的修改，会先保存草稿再发布。' : '';
  if (!(await ask(modal.confirm(hint + '发布后生成新版本，访问员之后开考将使用新版本。确认发布吗？')))) return;
  publishing.value = true;
  try {
    if (dirty.value && !(await saveDraft(true))) return;
    try {
      const res = await publishExamPaper(props.scope, props.paperId);
      modal.msgSuccess('已发布为 v' + res.data);
    } catch (e: any) {
      showProblems('发布失败', '以下问题需要先处理', e?.message ?? String(e));
      return;
    }
    await load();
    emit('changed');
  } finally {
    publishing.value = false;
  }
};

// ---- 历史版本
const versionsVisible = ref(false);
const versionsLoading = ref(false);
const versions = ref<ExamVersionVO[]>([]);
const openVersions = async () => {
  versionsVisible.value = true;
  versionsLoading.value = true;
  try {
    versions.value = (await listExamVersions(props.scope, props.paperId)).data ?? [];
  } finally {
    versionsLoading.value = false;
  }
};

// ---- 预览
const previewVisible = ref(false);

// ---- 材料上传
interface UploadItem { id: number; name: string; percent: number; error: string; abort: AbortController }
const uploads = ref<UploadItem[]>([]);
let uploadSeq = 0;
const formatSize = (n: number) => (n >= 1024 * 1024 ? (n / 1024 / 1024).toFixed(1) + ' MB' : Math.max(1, Math.round(n / 1024)) + ' KB');
const dismissUpload = (id: number) => { uploads.value = uploads.value.filter((u) => u.id !== id); };

const startUpload = (file: File) => {
  if (form.materials.length + uploads.value.length >= MAX_MATERIALS) {
    modal.msgWarning('每份试卷最多 ' + MAX_MATERIALS + ' 份培训材料');
    return false;
  }
  const checked = checkMaterialFile(file);
  if ('error' in checked) {
    modal.msgError(checked.error);
    return false;
  }
  const item = reactive<UploadItem>({ id: ++uploadSeq, name: file.name, percent: 0, error: '', abort: new AbortController() });
  uploads.value.push(item);
  uploadMaterial({
    scope: props.scope,
    paperId: props.paperId,
    file,
    kind: checked.kind,
    title: file.name.replace(/\.[^.]+$/, '').slice(0, 100),
    signal: item.abort.signal,
    onProgress: (loaded, total) => { item.percent = Math.min(99, Math.floor((loaded / total) * 100)); }
  }).then((material) => {
    form.materials.push(material);
    dismissUpload(item.id);
    modal.msgSuccess('“' + file.name + '”上传完成，保存草稿后生效');
  }, (e: any) => {
    if (item.abort.signal.aborted) return dismissUpload(item.id);
    item.error = '上传失败：' + (e?.message ?? '请检查网络后重试');
  });
  return false;
};

const moveMaterial = (i: number, delta: -1 | 1) => {
  const j = i + delta;
  if (j < 0 || j >= form.materials.length) return;
  [form.materials[i], form.materials[j]] = [form.materials[j], form.materials[i]];
};

// ---- 材料预览：http 地址直接用，服务内地址带令牌取成 Blob
const viewer = reactive({ visible: false, loading: false, title: '', kind: '', src: '' });
let blobUrl = '';
const closeViewer = () => {
  if (blobUrl) URL.revokeObjectURL(blobUrl);
  blobUrl = '';
  viewer.src = '';
};
const openMaterial = async (m: ExamMaterialVO) => {
  closeViewer();
  Object.assign(viewer, { visible: true, loading: true, title: m.title, kind: m.kind, src: '' });
  try {
    const url = (await getExamMaterialUrl(props.scope, m.materialId)).data;
    if (/^https?:\/\//i.test(url)) {
      viewer.src = url;
    } else {
      const blob = await fetchExamBlob(url);
      blobUrl = URL.createObjectURL(new Blob([blob], { type: m.kind === 'video' ? 'video/mp4' : 'application/pdf' }));
      viewer.src = blobUrl;
    }
  } catch {
    viewer.visible = false;
  } finally {
    viewer.loading = false;
  }
};

// ---- 离开
const confirmLeave = async (): Promise<boolean> => {
  if (!dirty.value && !uploads.value.some((u) => !u.error)) return true;
  return ask(modal.confirm(dirty.value ? '有未保存的修改，离开后会丢失。确认离开吗？' : '还有材料正在上传，离开后会中断。确认离开吗？'));
};
const handleClose = async () => {
  if (await confirmLeave()) emit('close');
};
const warnUnload = (e: BeforeUnloadEvent) => {
  if (dirty.value) e.preventDefault();
};

watch(() => props.paperId, load);
onMounted(() => {
  void load();
  window.addEventListener('beforeunload', warnUnload);
});
onBeforeUnmount(() => {
  window.removeEventListener('beforeunload', warnUnload);
  uploads.value.forEach((u) => u.abort.abort());
  closeViewer();
});

defineExpose({ confirmLeave, dirty, reload: load });
</script>

<style scoped>
.paper-editor { min-height: 200px; container-type: inline-size; }
.editor-bar { display: flex; justify-content: space-between; align-items: center; gap: var(--space-3); flex-wrap: wrap; margin-bottom: var(--space-3); }
.editor-title { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-2); font-size: var(--fs-section); min-width: 0; }
.editor-title strong { overflow-wrap: anywhere; min-width: 0; }
.editor-actions { display: flex; gap: var(--space-2); flex-wrap: wrap; margin-inline-start: auto; }
.section { padding: var(--space-4); margin-bottom: var(--space-3); }
.section h3 { margin: 0 0 12px; font-size: 15px; }
.section-head { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; margin-bottom: 8px; }
.section-head h3 { margin: 0; }
.hint { margin-left: 12px; color: var(--text-muted); font-size: 12px; }
.hint.block { display: block; margin: 0 0 8px; }
.upload-row { display: flex; align-items: center; gap: 12px; margin-bottom: 6px; }
.upload-name { width: 220px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.upload-bar { flex: 1; }
.upload-error { color: var(--el-color-danger); font-size: 12px; }
.editor-summary { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-3); padding: var(--space-3) 0; margin-bottom: var(--space-3); border-block: 1px solid var(--el-border-color-lighter); color: var(--text-muted); font-size: var(--fs-meta); }
.editor-summary strong { color: var(--text-primary); }
.summary-actions { display: flex; flex-wrap: wrap; gap: var(--space-2); margin-inline-start: auto; }
.editor-actions :deep(.el-button + .el-button), .summary-actions :deep(.el-button + .el-button) { margin-left: 0; }
.question-workspace { display: grid; grid-template-columns: minmax(200px, 280px) minmax(0, 1fr); gap: var(--space-3); align-items: start; }
.question-outline, .question-panel { min-width: 0; padding: var(--space-4); }
.question-outline { display: flex; flex-direction: column; gap: var(--space-3); position: sticky; top: var(--space-2); }
.question-outline h3 { margin: 0; font-size: var(--fs-section); }
.question-list { min-height: 160px; max-height: 48vh; overflow-y: auto; }
.outline-item { display: flex; align-items: flex-start; gap: var(--space-3); text-align: left; width: 100%; padding: var(--space-3); border: 0; border-radius: var(--radius-sm); color: var(--text-primary); background: transparent; cursor: pointer; overflow-wrap: anywhere; }
.outline-item:hover { background: var(--surface-container-low); }
.outline-item.selected { background: var(--el-color-primary-light-9); color: var(--el-color-primary); font-weight: 600; box-shadow: inset 3px 0 var(--el-color-primary); }
.outline-no { color: var(--text-muted); flex: none; font-variant-numeric: tabular-nums; }
.outline-footer { display: flex; flex-wrap: wrap; justify-content: space-between; gap: var(--space-2); border-top: 1px solid var(--el-border-color-lighter); padding-top: var(--space-2); }
.question-panel { min-height: 320px; }
.question-title, .question-tools { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-2); }
.question-tools :deep(.el-button + .el-button) { margin-left: 0; }
.field-label { display: block; font-weight: 600; margin: var(--space-4) 0 var(--space-2); }
.field-label .hint { font-weight: 400; }
.answer-label { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-2); }
.answer-label strong { color: var(--el-color-primary); margin-inline-start: auto; }
@container (max-width: 760px) {
  .question-workspace { grid-template-columns: minmax(0, 1fr); }
  .question-outline { position: static; }
  .question-list { min-height: 0; max-height: 24vh; }
  .question-head { flex-wrap: wrap; gap: var(--space-2); }
}

.question-head { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: var(--space-2); margin-bottom: var(--space-2); }
.options { margin: 10px 0; display: flex; flex-direction: column; gap: 6px; align-items: flex-start; }
.option-row { display: flex; align-items: center; gap: 8px; width: 100%; }
.option-radio { margin-right: 0; }
.option-letter { width: 18px; text-align: center; color: var(--text-muted); }
.preview-q { margin-bottom: 16px; }
.preview-title { font-weight: 600; margin-bottom: 6px; white-space: pre-wrap; }
.preview-o { margin-left: 16px; line-height: 1.8; white-space: pre-wrap; }
.problem-lines { margin: 0; padding-left: 20px; line-height: 1.8; max-height: 50vh; overflow: auto; }
.viewer { min-height: 200px; }
.viewer-media { width: 100%; height: 70vh; border: 0; }
</style>
