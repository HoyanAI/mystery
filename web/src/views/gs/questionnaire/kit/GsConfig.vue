<template>
  <div class="gs-cfg">
    <div class="gs-cfg__item">
      <el-checkbox :model-value="gs.required" @update:model-value="(v: any) => patch({ required: !!v })">必答</el-checkbox>
      <div v-if="!gs.required" class="gs-cfg__tip">选答题不计分。勾选「必答」后，分值、权重和评分来源才会生效。</div>
    </div>

    <h4 class="gs-cfg__heading">计分设置</h4>
    <div class="gs-cfg__grid">
      <div class="gs-cfg__item">
        <label>分值（0 为不计分）</label>
        <el-input-number :model-value="gs.score" size="small" :min="0" :max="10000" :precision="2" controls-position="right" @update:model-value="(v?: number) => patch({ score: v ?? 0 })" />
      </div>
      <div class="gs-cfg__item">
        <label>权重（加权模式用）</label>
        <el-input-number :model-value="gs.weight" size="small" :min="0.01" :max="10000" :precision="2" controls-position="right" @update:model-value="(v?: number) => patch({ weight: v ?? 1 })" />
      </div>
    </div>

    <div class="gs-cfg__item">
      <label>评分来源</label>
      <el-select size="small" :model-value="gs.scoreSource" @update:model-value="(v: string) => patch({ scoreSource: v as ScoreSource })">
        <el-option
          v-for="s in SCORE_SOURCES"
          :key="s"
          :label="SCORE_SOURCE_LABELS[s]"
          :value="s"
          :disabled="gs.required && gs.hiddenFromVisitor && gs.score > 0 && s !== 'ck'"
        />
      </el-select>
      <div v-if="gs.required && gs.hiddenFromVisitor && gs.score > 0" class="gs-cfg__tip">对访问员隐藏的计分题只能由 CK 评分</div>
    </div>

    <h4 class="gs-cfg__heading">可见范围</h4>
    <div class="gs-cfg__switches">
      <el-checkbox :model-value="gs.hiddenFromVisitor" @update:model-value="setHiddenFromVisitor">对访问员隐藏</el-checkbox>
      <el-checkbox :model-value="gs.hiddenFromClient" @update:model-value="(v: any) => patch({ hiddenFromClient: !!v })">对客户隐藏</el-checkbox>
    </div>

    <h4 class="gs-cfg__heading">题型设置</h4>
    <div class="gs-cfg__item">
      <label>题型</label>
      <el-select v-if="isAttachment" size="small" :model-value="gs.kind" @update:model-value="setKind">
        <el-option v-for="k in ATTACHMENT_KINDS" :key="k" :label="KIND_LABELS[k]" :value="k" />
      </el-select>
      <el-tag v-else size="small" type="info">{{ kindLabel }}</el-tag>
      <el-checkbox v-if="gs.kind === 'audio' || gs.kind === 'video'" :model-value="gs.transcribe" @update:model-value="(v: any) => patch({ transcribe: !!v })">
        转写
      </el-checkbox>
    </div>

    <div v-if="gs.kind === 'rating'" class="gs-cfg__item">
      <label>满分（评分上限，1 到 1000）</label>
      <el-input-number :model-value="gs.maxRating ?? 5" size="small" :min="1" :max="1000" :precision="0" controls-position="right" @update:model-value="(v?: number) => patch({ maxRating: v ?? 5 })" />
    </div>

    <div v-if="isAttachment" class="gs-cfg__item">
      <label>附件格式（扩展名，可自行输入）</label>
      <el-select
        size="small"
        multiple
        filterable
        allow-create
        default-first-option
        :model-value="gs.attachmentFormats ?? []"
        placeholder="不限制"
        @update:model-value="setFormats"
      >
        <el-option v-for="f in formatSuggestions" :key="f" :label="f" :value="f" />
      </el-select>
    </div>

    <template v-if="gs.kind === 'number'">
      <div class="gs-cfg__grid">
        <div class="gs-cfg__item">
          <label>最小值</label>
          <el-input-number :model-value="gs.min" size="small" :min="-10000" :max="10000" controls-position="right" @update:model-value="(v?: number) => patch({ min: v ?? undefined })" />
        </div>
        <div class="gs-cfg__item">
          <label>最大值</label>
          <el-input-number :model-value="gs.max" size="small" :min="-10000" :max="10000" controls-position="right" @update:model-value="(v?: number) => patch({ max: v ?? undefined })" />
        </div>
      </div>
      <div class="gs-cfg__item">
        <label>小数位（0 到 6）</label>
        <el-input-number :model-value="gs.precision" size="small" :min="0" :max="6" :precision="0" controls-position="right" @update:model-value="(v?: number) => patch({ precision: v ?? undefined })" />
      </div>
    </template>

    <details v-if="gs.kind === 'single'" class="gs-cfg__jumps" open>
      <summary>跳转设置 · {{ jumpCount ? `已配置 ${jumpCount} 项` : '未配置' }}</summary>
      <div class="gs-cfg__jump-content">
        <div v-if="gs.hiddenFromVisitor" class="gs-cfg__tip">对访问员隐藏的题不能带跳转</div>
        <template v-else>
          <div class="gs-cfg__tip">选了某个选项后跳到后面的题。</div>
          <div v-if="!optionRows.length" class="gs-cfg__tip">先添加选项</div>
          <div v-for="o in optionRows" :key="o.value" class="gs-cfg__jump">
            <label class="gs-cfg__jump-label">{{ o.label || '(空选项)' }}</label>
            <el-select
              size="small"
              clearable
              placeholder="不跳转"
              :aria-label="`${o.label || '(空选项)'}的跳转目标`"
              :model-value="gs.jumps?.[o.value] ?? ''"
              @visible-change="(open: boolean) => open && refreshCandidates()"
              @update:model-value="(v: string) => setJump(o.value, v)"
            >
              <el-option v-if="jumpMissing(o.value)" :label="'（目标已不存在）' + gs.jumps?.[o.value]" :value="gs.jumps?.[o.value] ?? ''" disabled />
              <el-option v-for="c in candidates" :key="c.value" :label="c.label" :value="c.value" />
            </el-select>
          </div>
        </template>
      </div>
    </details>
  </div>
</template>

<script setup lang="ts">
import {
  ATTACHMENT_KINDS,
  ATTACHMENT_TYPE,
  GsBlock,
  JumpCandidate,
  KIND_LABELS,
  Kind,
  SCORE_SOURCES,
  SCORE_SOURCE_LABELS,
  ScoreSource,
  defaultGs,
  jumpCandidates
} from '../schema/convert';

const props = defineProps<{ modelValue?: Partial<GsBlock>; ruleType?: string }>();
const emit = defineEmits<{ (e: 'update:modelValue', v: GsBlock): void }>();

const designer = inject<any>('designer', null);
const activeRule = (): any => designer?.setupState?.activeRule;

const ruleType = computed(() => props.ruleType ?? activeRule()?.type ?? 'input');
const isAttachment = computed(() => ruleType.value === ATTACHMENT_TYPE);

const gs = computed<GsBlock>(() => ({ ...defaultGs(ruleType.value), ...(props.modelValue ?? {}) }) as GsBlock);
const kindLabel = computed(() => {
  if (ruleType.value === 'slider') return '滑块';
  if (ruleType.value === 'textarea') return KIND_LABELS.textarea;
  return KIND_LABELS[gs.value.kind];
});
const jumpCount = computed(() => Object.keys(gs.value.jumps ?? {}).length);

const optionRows = computed(() =>
  ((activeRule()?.options ?? []) as any[]).map((o) => ({ label: String(o?.label ?? o?.text ?? ''), value: String(o?.value ?? '') })).filter((o) => o.value)
);

const candidates = ref<JumpCandidate[]>([]);
const refreshCandidates = () => {
  const rules = designer?.setupState?.getRule?.() ?? [];
  candidates.value = jumpCandidates(rules, String(activeRule()?.field ?? ''));
};
onMounted(refreshCandidates);

const jumpMissing = (optionValue: string) => {
  const t = gs.value.jumps?.[optionValue];
  return !!t && !candidates.value.some((c) => c.value === t);
};

const FORMAT_SUGGESTIONS: Record<string, string[]> = {
  image: ['jpg', 'jpeg', 'png', 'gif', 'webp'],
  audio: ['mp3', 'm4a', 'wav', 'aac'],
  video: ['mp4', 'mov'],
  document: ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx']
};
const formatSuggestions = computed(() => FORMAT_SUGGESTIONS[gs.value.kind] ?? []);

/** 画布控件与右栏属性即时同步。 */
const syncCanvasProps = (next: GsBlock) => {
  const r = activeRule();
  if (r && r.type === ATTACHMENT_TYPE) {
    r.props = { ...(r.props ?? {}), kind: next.kind, formats: (next.attachmentFormats ?? []).join(',') };
  }
  if (r?.type === 'slider') r.props = { ...r.props, min: 0, max: next.maxRating, step: 1 };
  if (r?.type === 'rate') r.props = { ...r.props, count: next.maxRating ?? 5 };
};

const patch = (p: Partial<GsBlock>) => {
  // 用 JSON 往返去掉值为 undefined 的键
  const next = JSON.parse(JSON.stringify({ ...gs.value, ...p })) as GsBlock;
  if (next.required && next.score > 0 && next.hiddenFromVisitor) next.scoreSource = 'ck';
  syncCanvasProps(next);
  emit('update:modelValue', next);
};

const setKind = (k: Kind) => {
  const p: Partial<GsBlock> = { kind: k, attachmentFormats: [] };
  if (k !== 'audio' && k !== 'video') p.transcribe = false;
  patch(p);
};

const setFormats = (list: string[]) => {
  const norm = Array.from(new Set(list.map((s) => String(s).trim().toLowerCase().replace(/^\./, '')).filter(Boolean)));
  patch({ attachmentFormats: norm });
};

const setHiddenFromVisitor = (v: any) => {
  const hidden = !!v;
  const p: Partial<GsBlock> = { hiddenFromVisitor: hidden };
  if (hidden) {
    p.jumps = undefined;
  }
  patch(p);
};

const setJump = (optionValue: string, target?: string) => {
  const jumps = { ...(gs.value.jumps ?? {}) };
  if (target) jumps[optionValue] = target;
  else delete jumps[optionValue];
  patch({ jumps: Object.keys(jumps).length ? jumps : undefined });
};
</script>

<style scoped>
.gs-cfg { display: flex; flex-direction: column; gap: var(--space-2); min-width: 0; line-height: var(--lh-body, 1.5); }
.gs-cfg__item { display: flex; flex-direction: column; align-items: stretch; gap: var(--space-1); min-width: 0; }
.gs-cfg__item > label { font-size: var(--fs-body, var(--el-font-size-base)); color: var(--el-text-color-regular); }
.gs-cfg__item > .el-tag { align-self: flex-start; }
.gs-cfg__grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-2); }
.gs-cfg__item :deep(.el-input-number), .gs-cfg__item :deep(.el-select) { width: 100%; }
.gs-cfg__switches { display: flex; flex-wrap: wrap; gap: var(--space-1) var(--space-3); }
.gs-cfg :deep(.el-checkbox) { margin-right: 0; min-width: 0; }
.gs-cfg :deep(.el-checkbox__label) { white-space: normal; }
.gs-cfg__heading {
  margin: var(--space-1) 0 0;
  padding-top: var(--space-2);
  border-top: var(--el-border-width) solid var(--el-border-color-lighter);
  font-size: var(--fs-body, var(--el-font-size-base));
  font-weight: 600;
  color: var(--el-text-color-primary);
}
.gs-cfg__tip { color: var(--el-text-color-secondary); font-size: var(--fs-meta, var(--el-font-size-small)); line-height: var(--lh-meta, 1.5); overflow-wrap: anywhere; }
.gs-cfg__jumps { padding: var(--space-2); border: var(--el-border-width) solid var(--el-border-color-lighter); border-radius: var(--radius-sm); }
.gs-cfg__jumps > summary { cursor: pointer; font-weight: 600; color: var(--el-text-color-primary); }
.gs-cfg__jump-content { display: flex; flex-direction: column; gap: var(--space-2); padding-top: var(--space-2); }
.gs-cfg__jump { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 3fr); align-items: center; gap: var(--space-2); }
.gs-cfg__jump-label { overflow-wrap: anywhere; font-size: var(--fs-meta, var(--el-font-size-small)); line-height: var(--lh-meta, 1.5); }
.gs-cfg__jump :deep(.el-select) { min-width: 0; width: 100%; }
</style>
