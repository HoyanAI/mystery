<template>
  <div class="adjust">
    <header class="adjust-header">
      <h4>改分</h4>
      <el-input v-if="questions.length" v-model="keyword" clearable placeholder="搜索题干关键词" aria-label="搜索题干关键词" :prefix-icon="Search" />
      <span v-if="searchTerm" class="muted" role="status">匹配 {{ visibleQuestions.length }} 道题</span>
    </header>
    <div class="question-scroll">
      <el-empty v-if="!questions.length" description="没有可调整的题目" :image-size="40" />
      <el-empty v-else-if="!visibleQuestions.length" description="没有匹配的题目" :image-size="40" />
      <el-collapse v-else v-model="open">
        <el-collapse-item v-for="g in groups" :key="g.moduleKey" :name="g.moduleKey">
          <template #title>
            <b>{{ g.title }}</b>
            <span v-if="moduleOf(g.moduleKey)" class="muted module-score">
              模块分 {{ scoreText(moduleOf(g.moduleKey)?.currentScore) }} →
              <b :class="diffClass(moduleOf(g.moduleKey)?.currentScore, moduleOf(g.moduleKey)?.score)">{{ scoreText(moduleOf(g.moduleKey)?.score) }}</b>
            </span>
          </template>
          <div class="q heading" aria-hidden="true">
            <span>题目（含得分/分值）</span><span>当前</span><span>调整为</span><span>备注（可选）</span>
          </div>
          <div v-for="q in g.questions" :key="q.questionKey" class="q" :class="{ skipped: q.skipped }">
            <div class="q-head">
              <div class="q-title">
                <template v-for="(part, i) in highlightTitle(q.title, searchTerm)" :key="i">
                  <mark v-if="part.match">{{ part.text }}</mark><template v-else>{{ part.text }}</template>
                </template>
              </div>
              <div class="q-score">
                <template v-if="Number(q.maxScore) > 0">
                  得分 {{ scoreText(q.earned) }}
                  <template v-if="pq(q)">→ <b :class="diffClass(q.earned, pq(q)?.earned)">{{ scoreText(pq(q)?.earned) }}</b></template>
                  / 分值 {{ scoreText(q.maxScore) }}
                </template>
                <template v-else>不计分</template>
              </div>
              <div class="q-tags">
                <el-tag v-if="q.appealAdjusted" size="small" type="success">已调整</el-tag>
                <el-tag v-if="changedOf(q)" size="small" type="warning">预览有变化</el-tag>
                <el-tag v-if="q.skipped" size="small" type="info">已跳过</el-tag>
              </div>
            </div>
            <div class="q-answer">
              <span class="compact-label">当前</span>
              {{ q.judgeEditable ? '判定分 ' + scoreText(q.judged) : valueText(q, q.answer) }}
            </div>
            <template v-if="!q.skipped && edits[q.questionKey] && (q.judgeEditable || q.valueEditable)">
              <div class="q-edit">
                <span class="compact-label">调整为</span>
                <template v-if="q.judgeEditable">
                  <span class="lbl">新判定分</span>
                  <el-input-number v-model="edits[q.questionKey].judged" :min="0" :max="Number(q.maxScore ?? 0)" :precision="2" :step="0.5" :controls="false" placeholder="不改" :aria-label="q.title + ' 新判定分'" @change="invalidate" />
                  <span v-if="judgedError(q)" class="err">{{ judgedError(q) }}</span>
                </template>
                <template v-else>
                  <span class="lbl">新答案</span>
                  <el-select v-if="q.kind === 'single'" v-model="edits[q.questionKey].value" clearable :aria-label="q.title + ' 新答案'" @change="touch(q)">
                    <el-option v-for="o in q.options ?? []" :key="String(o.value)" :label="o.label" :value="o.value" />
                  </el-select>
                  <el-select v-else-if="q.kind === 'multi'" v-model="edits[q.questionKey].value" multiple clearable collapse-tags :aria-label="q.title + ' 新答案'" @change="touch(q)">
                    <el-option v-for="o in q.options ?? []" :key="String(o.value)" :label="o.label" :value="o.value" />
                  </el-select>
                  <el-input-number v-else-if="q.kind === 'rating'" v-model="edits[q.questionKey].value as any" :min="0" :max="q.maxRating ?? undefined" :precision="0" :aria-label="q.title + ' 新答案'" @change="touch(q)" />
                  <el-input-number v-else-if="q.kind === 'number'" v-model="edits[q.questionKey].value as any" :aria-label="q.title + ' 新答案'" @change="touch(q)" />
                  <el-input v-else v-model="edits[q.questionKey].value as any" :aria-label="q.title + ' 新答案'" @input="touch(q)" />
                </template>
              </div>
              <div class="q-comment">
                <span class="compact-label">备注（可选）</span>
                <el-input v-model="edits[q.questionKey].comment" placeholder="备注（可选）" :aria-label="q.title + ' 备注'" />
              </div>
            </template>
            <template v-else><span class="muted">—</span><span class="muted">—</span></template>
          </div>
        </el-collapse-item>
      </el-collapse>
    </div>

    <footer v-if="questions.length" class="adjust-footer">
      <el-input v-model="note" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="裁定说明（必填）" aria-label="裁定说明（必填）" />
      <div v-if="previewData" class="preview">
        总分 {{ scoreText(previewData.currentTotal) }} →
        <b :class="diffClass(previewData.currentTotal, previewData.total)">{{ scoreText(previewData.total) }}</b>
        <span class="muted">合格线 {{ scoreText(previewData.passLine) }}</span>
        <el-tag :type="previewData.passed ? 'success' : 'danger'">{{ passText(previewData.passed) }}</el-tag>
        <span v-if="previewData.currentPassed !== previewData.passed" class="muted">（原：{{ passText(previewData.currentPassed) }}）</span>
      </div>
      <div class="actions">
        <el-button @click="emit('cancel')">取消</el-button>
        <el-button :loading="busy" @click="doPreview">预览</el-button>
        <el-button type="primary" :loading="busy" @click="doAdjust">确认改分</el-button>
      </div>
    </footer>
  </div>
</template>
<script setup lang="ts">
import { computed, getCurrentInstance, reactive, ref, watch } from 'vue';
import { Search } from '@element-plus/icons-vue';
import { adjustAppeal, previewAppeal } from '@/api/gs/appeal';
import type { AppealPreview, AppealQuestion } from '@/api/gs/appeal/types';
import { ask } from '../../common/confirm';
import { collectItems, groupQuestions, filterQuestions, highlightTitle, initAppealEdit, scoreDiff, validateAdjust, validateJudged, valueText } from '../appeal';
import type { AppealEdit } from '../appeal';

const props = defineProps<{ appealId: number | string; questions: AppealQuestion[] }>();
const emit = defineEmits<{ (e: 'done'): void; (e: 'cancel'): void }>();
const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const edits = reactive<Record<string, AppealEdit>>({});
const note = ref('');
const busy = ref(false);
const open = ref<string[]>([]);
const previewData = ref<AppealPreview>();
const keyword = ref('');
const searchTerm = computed(() => keyword.value.trim());
const visibleQuestions = computed(() => filterQuestions(props.questions, searchTerm.value));
const groups = computed(() => groupQuestions(visibleQuestions.value));
let savedOpen: string[] = [];

watch(searchTerm, (term, previous) => {
  if (term) {
    if (!previous) savedOpen = [...open.value];
    open.value = groups.value.map((g) => g.moduleKey);
  } else {
    open.value = [...savedOpen];
  }
});

watch(
  () => props.questions,
  (qs) => {
    Object.keys(edits).forEach((k) => delete edits[k]);
    qs.forEach((q) => (edits[q.questionKey] = initAppealEdit(q)));
    savedOpen = groupQuestions(qs).map((g) => g.moduleKey);
    open.value = searchTerm.value ? groups.value.map((g) => g.moduleKey) : [...savedOpen];
    previewData.value = undefined;
  },
  { immediate: true }
);

const passText = (v: boolean | null | undefined) => (v === null || v === undefined ? '—' : v ? '合格' : '不合格');
const scoreText = (v: unknown) => (v === null || v === undefined || v === '' ? '—' : String(v));
const judgedError = (q: AppealQuestion) => validateJudged(edits[q.questionKey]?.judged, q.maxScore);
// 任何改动都使旧预览失效
const invalidate = () => (previewData.value = undefined);
const touch = (q: AppealQuestion) => {
  edits[q.questionKey].dirty = true;
  invalidate();
};
const pq = (q: AppealQuestion) => previewData.value?.questions.find((x) => x.questionKey === q.questionKey);
const changedOf = (q: AppealQuestion) => !!pq(q)?.changed;
const moduleOf = (key: string) => previewData.value?.modules.find((m) => m.moduleKey === key);
const diffClass = (a: unknown, b: unknown) => {
  const d = scoreDiff(a as any, b as any);
  return d > 0 ? 'up' : d < 0 ? 'down' : '';
};

const body = () => ({ note: note.value.trim(), items: collectItems(props.questions, edits) });

const doPreview = async () => {
  const err = validateAdjust(props.questions, edits, 'x');
  if (err) return proxy?.$modal.msgWarning(err);
  busy.value = true;
  try {
    previewData.value = (await previewAppeal(props.appealId, body())).data;
  } finally {
    busy.value = false;
  }
};

const doAdjust = async () => {
  const err = validateAdjust(props.questions, edits, note.value);
  if (err) return proxy?.$modal.msgWarning(err);
  if (!(await ask(proxy?.$modal.confirm(`确认改分？将生成新的报告版本，共调整 ${collectItems(props.questions, edits).length} 道题。`)))) return;
  busy.value = true;
  try {
    await adjustAppeal(props.appealId, body());
    proxy?.$modal.msgSuccess('已改分');
    emit('done');
  } finally {
    busy.value = false;
  }
};
</script>

<style scoped>
.adjust {
  display: flex;
  flex-direction: column;
  min-height: 0;
  min-width: 0;
  container-type: inline-size;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: var(--radius-sm);
}
.adjust-header, .adjust-footer {
  flex-shrink: 0;
  padding: var(--space-3);
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
  background: var(--el-bg-color);
}
.adjust-header h4 { margin: 0; font-size: var(--fs-section); }
.adjust-header :deep(.el-input) { flex: 1; min-width: 0; }
.question-scroll { flex: 1; min-height: 0; overflow: auto; padding-inline: var(--space-3); }
.question-scroll :deep(.el-collapse-item__header) {
  position: sticky;
  top: 0;
  z-index: 1;
  background: var(--el-bg-color);
}
.question-scroll :deep(.el-collapse-item__content) { padding-bottom: 0; }
.muted, .lbl { color: var(--el-text-color-secondary); font-size: var(--fs-meta); }
.module-score { margin-left: var(--space-2); }
.q {
  display: grid;
  grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr) minmax(0, 1.25fr) minmax(0, 1fr);
  gap: var(--space-2);
  padding-block: var(--space-2);
  align-items: start;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.q.heading {
  font-weight: 600;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
}
.q.skipped { color: var(--el-text-color-secondary); }
.q > * { min-width: 0; overflow-wrap: anywhere; }
.q-title { font-weight: 500; line-height: var(--lh-body); }
.q-title mark { color: var(--el-color-warning-dark-2); background: var(--el-color-warning-light-8); }
.q-score { color: var(--el-text-color-secondary); margin-top: var(--space-1); }
.q-tags { display: flex; flex-wrap: wrap; gap: var(--space-1); }
.q-answer { color: var(--el-text-color-regular); white-space: pre-wrap; }
.q-edit { display: flex; flex-direction: column; gap: var(--space-1); }
.q-edit :deep(.el-input-number), .q-edit :deep(.el-select), .q-edit :deep(.el-input) { width: 100%; }
.compact-label { display: none; }
.err { color: var(--el-color-danger); font-size: var(--fs-meta); }
.up { color: var(--el-color-success); font-weight: 600; }
.down { color: var(--el-color-danger); font-weight: 600; }
.adjust-footer { border-top: 1px solid var(--el-border-color-lighter); }
.preview { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-2); width: 100%; }
.actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: var(--space-2); width: 100%; }
.actions :deep(.el-button + .el-button) { margin-left: 0; }
@container (max-width: 600px) {
  .q { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .q.heading { display: none; }
  .q-head, .q-comment { grid-column: 1 / -1; }
  .compact-label { display: block; color: var(--el-text-color-secondary); font-size: var(--fs-meta); }
}
@media (max-width: 991px), (max-height: 600px) {
  .adjust-footer { position: sticky; bottom: 0; z-index: 2; }
}
@container (max-width: 360px) {
  .q { grid-template-columns: minmax(0, 1fr); }
}
</style>
