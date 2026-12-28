<template>
  <el-drawer :model-value="modelValue" class="gs-designer-theme" title="试填" size="min(760px, 100vw)" append-to-body destroy-on-close @update:model-value="(v: boolean) => emit('update:modelValue', v)">
    <el-alert type="info" show-icon :closable="false" class="mb-2" title="按草稿的结构作答，点“计算”由服务端算出跳过的题和得分。必答题都答完，才会记为试填通过（发布前需要）。" />
    <el-form label-position="top" class="trial-form">
      <el-card v-for="(m, mi) in contract" :key="m.field" class="mb-2" shadow="never">
        <template #header>
          <span>{{ m.title || '未命名模块' }}</span>
          <el-tag v-if="result?.skippedModules?.includes(m.field)" size="small" type="info" class="ml-2">整个模块被跳过</el-tag>
          <el-tag v-if="result && result.moduleScores && result.moduleScores[m.field] !== undefined && result.moduleScores[m.field] !== null" size="small" type="success" class="ml-2">
            模块分 {{ result.moduleScores[m.field] }}
          </el-tag>
        </template>
        <el-form-item v-for="(q, qi) in m.children" :key="q.field" :class="{ 'is-skipped': isSkipped(q.field) }">
          <template #label>
            <span>{{ mi + 1 }}.{{ qi + 1 }} {{ q.title || '(未命名题目)' }}</span>
            <el-tag v-if="q.gs.required" size="small" type="danger" class="ml-1">必答</el-tag>
            <el-tag v-else size="small" type="info" class="ml-1">选答 · 不计分</el-tag>
            <el-tag v-if="q.gs.hiddenFromVisitor" size="small" type="warning" class="ml-1">CK 填写</el-tag>
            <el-tag v-if="q.gs.hiddenFromClient" size="small" type="info" class="ml-1">客户不可见</el-tag>
            <el-tag v-if="isSkipped(q.field)" size="small" type="info" class="ml-1">被跳过</el-tag>
            <el-tag v-if="missing(q.field)" size="small" type="danger" class="ml-1">必答未答</el-tag>
            <span v-if="q.gs.required && result?.questionScores?.[q.field] != null" class="ml-2 score">
              得分 {{ result.questionScores[q.field] }} / {{ q.gs.score }}
            </span>
          </template>
          <div class="trial-q">
            <el-radio-group v-if="q.gs.kind === 'single'" v-model="inputs[q.field].value">
              <el-radio v-for="o in q.options ?? []" :key="o.value" :value="o.value">{{ o.label }}<template v-if="q.gs.required && q.gs.score > 0">（{{ o.score }} 分）</template></el-radio>
            </el-radio-group>
            <el-checkbox-group v-else-if="q.gs.kind === 'multi'" v-model="inputs[q.field].value">
              <el-checkbox v-for="o in q.options ?? []" :key="o.value" :value="o.value">{{ o.label }}<template v-if="q.gs.required && q.gs.score > 0">（{{ o.score }} 分）</template></el-checkbox>
            </el-checkbox-group>
            <el-input v-else-if="isMultiline(q)" v-model="inputs[q.field].value" type="textarea" :rows="3" :placeholder="q.props?.placeholder || '文字作答'" />
            <el-input v-else-if="q.gs.kind === 'text'" v-model="inputs[q.field].value" :placeholder="q.props?.placeholder || '文字作答'" />
            <el-input-number
              v-else-if="q.gs.kind === 'number'"
              v-model="inputs[q.field].value"
              :min="q.gs.min"
              :max="q.gs.max"
              :precision="q.gs.precision"
              controls-position="right"
            />
            <template v-else-if="q.gs.kind === 'rating'">
              <div v-if="ratingControl(q) === 'slider'" class="rating-slider">
                <el-slider
                  :model-value="inputs[q.field].value ?? 0"
                  :min="0"
                  :max="q.gs.maxRating ?? 5"
                  :aria-label="q.title"
                  @update:model-value="(value: number | number[]) => (inputs[q.field].value = typeof value === 'number' && value ? value : undefined)"
                />
                <span class="rating-range">0–{{ q.gs.maxRating ?? 5 }} · {{ inputs[q.field].value ?? '未作答' }}</span>
                <el-button link type="primary" :disabled="!inputs[q.field].value" @click="inputs[q.field].value = undefined">清空</el-button>
              </div>
              <el-rate v-else-if="ratingControl(q) === 'stars'" v-model="inputs[q.field].value" :max="q.gs.maxRating ?? 5" clearable />
              <el-input-number v-else v-model="inputs[q.field].value" :min="0" :max="q.gs.maxRating ?? 5" controls-position="right" />
            </template>
            <el-date-picker v-else-if="q.gs.kind === 'date'" v-model="inputs[q.field].value" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" />
            <el-time-picker v-else-if="q.gs.kind === 'time'" v-model="inputs[q.field].value" value-format="HH:mm:ss" placeholder="选择时间" />
            <el-checkbox v-else v-model="inputs[q.field].uploaded">已上传附件（{{ KIND_LABELS[q.gs.kind] }}，试填不实际上传）</el-checkbox>
          </div>
          <div v-if="needsJudged(q)" class="trial-judged">
            <span>判定得分（{{ SCORE_SOURCE_LABELS[q.gs.scoreSource] }}给出，0 到 {{ q.gs.score }}）</span>
            <el-input-number v-model="inputs[q.field].judged" :min="0" :max="q.gs.score" :precision="2" controls-position="right" size="small" />
          </div>
        </el-form-item>
      </el-card>
    </el-form>

    <el-card v-if="result" shadow="never" class="mb-2">
      <template #header>
        <span>试填结果</span>
        <el-tag :type="result.passed ? 'success' : 'warning'" class="ml-2">{{ result.passed ? '通过，已记录试填' : '必答题未答完，未记录' }}</el-tag>
      </template>
      <div class="result-line">本次试填成绩 <b>{{ result.total ?? '无（分母为 0）' }}</b></div>
      <div class="result-line">
        模块分：
        <span v-for="m in contract" :key="m.field" class="ml-2">{{ m.title || m.field }} {{ result.moduleScores?.[m.field] ?? '-' }}</span>
      </div>
      <div class="result-line">被跳过的题：{{ skippedTitles.length ? skippedTitles.join('、') : '无' }}</div>
      <div class="result-line">必答未答：{{ missingTitles.length ? missingTitles.join('、') : '无' }}</div>
    </el-card>

    <template #footer>
      <el-button @click="reset">重置作答</el-button>
      <el-button type="primary" :loading="loading" @click="submit">计算</el-button>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
import { trialQuestionnaire } from '@/api/gs/questionnaire';
import { TrialResult } from '@/api/gs/questionnaire/types';
import { ContractModule, KIND_LABELS, SCORE_SOURCE_LABELS, isMultiline } from '../schema/convert';
import { TrialInput, buildTrialAnswers, needsJudged, ratingControl } from '../schema/trial';

const props = defineProps<{ modelValue: boolean; questionnaireId: number | string; contract: ContractModule[] }>();
const emit = defineEmits<{ (e: 'update:modelValue', v: boolean): void; (e: 'passed'): void }>();

const inputs = reactive<Record<string, TrialInput>>({});
const result = ref<TrialResult>();
const loading = ref(false);

const questions = computed(() => props.contract.flatMap((m) => m.children));
const titleOf = (field: string) => questions.value.find((q) => q.field === field)?.title || field;

const init = () => {
  Object.keys(inputs).forEach((k) => delete inputs[k]);
  questions.value.forEach((q) => {
    inputs[q.field] = { value: q.gs.kind === 'multi' ? [] : undefined, judged: undefined, uploaded: false };
  });
  result.value = undefined;
};
watch(() => [props.modelValue, props.contract], () => props.modelValue && init(), { immediate: true });

const reset = init;

const isSkipped = (field: string) => !!result.value?.skipped?.includes(field);
const missing = (field: string) => !!result.value?.missingRequired?.includes(field);
const skippedTitles = computed(() => (result.value?.skipped ?? []).map(titleOf));
const missingTitles = computed(() => (result.value?.missingRequired ?? []).map(titleOf));

const submit = async () => {
  loading.value = true;
  try {
    const res = await trialQuestionnaire(props.questionnaireId, buildTrialAnswers(props.contract, inputs));
    result.value = res.data;
    if (res.data.passed) emit('passed');
  } finally {
    loading.value = false;
  }
};
</script>

<style scoped>
.rating-slider { display: flex; align-items: center; gap: 16px; width: 100%; padding: 0 8px; flex-wrap: wrap; }
.rating-slider :deep(.el-slider) { flex: 1 1 140px; }
.rating-range { color: var(--el-text-color-secondary); white-space: nowrap; }
.trial-q { width: 100%; }
.trial-judged { margin-top: 6px; display: flex; align-items: center; gap: 8px; font-size: 12px; color: var(--el-text-color-secondary); }
.is-skipped { opacity: 0.5; }
.score { color: var(--el-color-success); font-size: 12px; }
.result-line { line-height: 2; }
.ml-1 { margin-left: 4px; }
.ml-2 { margin-left: 8px; }
</style>
