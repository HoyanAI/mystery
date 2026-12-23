<template>
  <div class="adjust">
    <el-empty v-if="!questions.length" description="没有可调整的题目" :image-size="40" />
    <el-collapse v-else v-model="open">
      <el-collapse-item v-for="g in groups" :key="g.moduleKey" :name="g.moduleKey">
        <template #title>
          <b>{{ g.title }}</b>
          <span v-if="moduleOf(g.moduleKey)" class="muted ml-2">
            模块分 {{ scoreText(moduleOf(g.moduleKey)?.currentScore) }} →
            <b :class="diffClass(moduleOf(g.moduleKey)?.currentScore, moduleOf(g.moduleKey)?.score)">{{ scoreText(moduleOf(g.moduleKey)?.score) }}</b>
          </span>
        </template>
        <div v-for="q in g.questions" :key="q.questionKey" class="q" :class="{ skipped: q.skipped }">
          <div class="q-head">
            <span class="q-title">{{ q.title }}</span>
            <el-tag v-if="q.appealAdjusted" size="small" type="warning" class="ml-2">已调整</el-tag>
            <el-tag v-if="changedOf(q)" size="small" type="success" class="ml-2">预览有变化</el-tag>
            <el-tag v-if="q.skipped" size="small" type="info" class="ml-2">已跳过</el-tag>
            <span v-if="Number(q.maxScore) > 0" class="q-score">
              得分 {{ scoreText(q.earned) }}
              <template v-if="pq(q)">
                → <b :class="diffClass(q.earned, pq(q)?.earned)">{{ scoreText(pq(q)?.earned) }}</b>
              </template>
              / 分值 {{ scoreText(q.maxScore) }}
            </span>
            <span v-else class="q-score">不计分</span>
          </div>
          <div class="q-answer">当前：{{ q.judgeEditable ? '判定分 ' + scoreText(q.judged) : valueText(q, q.answer) }}</div>
          <div v-if="!q.skipped && edits[q.questionKey] && (q.judgeEditable || q.valueEditable)" class="q-edit">
            <template v-if="q.judgeEditable">
              <span class="lbl">新判定分</span>
              <el-input-number v-model="edits[q.questionKey].judged" :min="0" :max="Number(q.maxScore ?? 0)" :precision="2" :step="0.5" :controls="false" placeholder="不改" @change="invalidate" />
              <span v-if="judgedError(q)" class="err">{{ judgedError(q) }}</span>
            </template>
            <template v-else>
              <span class="lbl">新答案</span>
              <el-select v-if="q.kind === 'single'" v-model="edits[q.questionKey].value" clearable style="width: 240px" @change="touch(q)">
                <el-option v-for="o in q.options ?? []" :key="String(o.value)" :label="o.label" :value="o.value" />
              </el-select>
              <el-select v-else-if="q.kind === 'multi'" v-model="edits[q.questionKey].value" multiple clearable collapse-tags style="width: 320px" @change="touch(q)">
                <el-option v-for="o in q.options ?? []" :key="String(o.value)" :label="o.label" :value="o.value" />
              </el-select>
              <el-input-number v-else-if="q.kind === 'rating'" v-model="edits[q.questionKey].value as any" :min="0" :max="q.maxRating ?? undefined" :precision="0" @change="touch(q)" />
              <el-input-number v-else-if="q.kind === 'number'" v-model="edits[q.questionKey].value as any" @change="touch(q)" />
              <el-input v-else v-model="edits[q.questionKey].value as any" style="width: 320px" @input="touch(q)" />
            </template>
            <el-input v-model="edits[q.questionKey].comment" placeholder="备注（可选）" style="width: 220px" class="ml-2" />
          </div>
        </div>
      </el-collapse-item>
    </el-collapse>

    <template v-if="questions.length">
      <el-input v-model="note" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="裁定说明（必填）" class="mt" />
      <div v-if="previewData" class="preview">
        总分 {{ scoreText(previewData.currentTotal) }} →
        <b :class="diffClass(previewData.currentTotal, previewData.total)">{{ scoreText(previewData.total) }}</b>
        <span class="muted ml-2">合格线 {{ scoreText(previewData.passLine) }}</span>
        <el-tag :type="previewData.passed ? 'success' : 'danger'" class="ml-2">{{ passText(previewData.passed) }}</el-tag>
        <span v-if="previewData.currentPassed !== previewData.passed" class="muted ml-2">（原：{{ passText(previewData.currentPassed) }}）</span>
      </div>
      <div class="actions">
        <el-button :loading="busy" @click="doPreview">预览</el-button>
        <el-button type="primary" :loading="busy" @click="doAdjust">确认改分</el-button>
        <el-button @click="emit('cancel')">取消</el-button>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { adjustAppeal, previewAppeal } from '@/api/gs/appeal';
import type { AppealPreview, AppealQuestion } from '@/api/gs/appeal/types';
import { ask } from '../../common/confirm';
import { collectItems, groupQuestions, initAppealEdit, scoreDiff, validateAdjust, validateJudged, valueText } from '../appeal';
import type { AppealEdit } from '../appeal';

const props = defineProps<{ appealId: number | string; questions: AppealQuestion[] }>();
const emit = defineEmits<{ (e: 'done'): void; (e: 'cancel'): void }>();
const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const edits = reactive<Record<string, AppealEdit>>({});
const note = ref('');
const busy = ref(false);
const open = ref<string[]>([]);
const previewData = ref<AppealPreview>();
const groups = computed(() => groupQuestions(props.questions));

watch(
  () => props.questions,
  (qs) => {
    Object.keys(edits).forEach((k) => delete edits[k]);
    qs.forEach((q) => (edits[q.questionKey] = initAppealEdit(q)));
    open.value = groupQuestions(qs).map((g) => g.moduleKey);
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
.muted { color: var(--el-text-color-secondary); font-size: 12px; }
.ml-2 { margin-left: 8px; }
.mt { margin-top: 12px; }
.q { padding: 8px 0; border-bottom: 1px solid var(--el-border-color-lighter); }
.q.skipped { opacity: 0.5; }
.q-head { display: flex; align-items: center; }
.q-title { font-weight: 500; }
.q-score { margin-left: auto; color: var(--el-text-color-secondary); }
.q-answer { margin-top: 4px; color: var(--el-text-color-regular); white-space: pre-wrap; word-break: break-all; }
.q-edit { margin-top: 6px; display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.lbl { color: var(--el-text-color-secondary); }
.err { color: var(--el-color-danger); font-size: 12px; }
.up { color: var(--el-color-success); font-weight: 600; }
.down { color: var(--el-color-danger); font-weight: 600; }
.preview { margin-top: 12px; font-size: 16px; }
.actions { margin-top: 12px; }
</style>
