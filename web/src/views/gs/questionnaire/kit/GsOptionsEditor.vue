<template>
  <div class="gs-opts">
    <div v-for="(o, i) in rows" :key="o.value || i" class="gs-opts__row">
      <el-input :model-value="o.label" size="small" placeholder="选项文字" :aria-label="`第 ${i + 1} 个选项文字`" maxlength="200" @update:model-value="(v: string) => emitRows(renameOption(rows, i, v))" />
      <el-input-number
        :model-value="o.score"
        size="small"
        :min="0"
        :max="10000"
        :precision="2"
        :step="1"
        :controls="false"
        :aria-label="`第 ${i + 1} 个选项分值`"
        class="gs-opts__score"
        @update:model-value="(v: number | undefined) => emitRows(setOptionScore(rows, i, v ?? 0))"
      />
      <div class="gs-opts__actions">
        <el-button size="small" link :aria-label="`上移第 ${i + 1} 个选项`" :disabled="i === 0" @click="move(i, -1)">上</el-button>
        <el-button size="small" link :aria-label="`下移第 ${i + 1} 个选项`" :disabled="i === rows.length - 1" @click="move(i, 1)">下</el-button>
        <el-button size="small" link type="danger" :aria-label="`删除第 ${i + 1} 个选项`" @click="emitRows(removeOption(rows, i))">删</el-button>
      </div>
    </div>
    <div class="gs-opts__head">每行：选项文字、分值。选项值由系统自动生成，改文字不会改变它。</div>
    <el-button size="small" type="primary" plain @click="emitRows(addOption(rows))">添加选项</el-button>
  </div>
</template>

<script setup lang="ts">
import { GsOption, addOption, removeOption, renameOption, setOptionScore } from '../schema/convert';

const props = defineProps<{ modelValue?: any[] }>();
const emit = defineEmits<{ (e: 'update:modelValue', v: GsOption[]): void }>();

/** 兼容设计器默认的 text 字段；缺值的选项在这里补上，保证编辑器里每行都有稳定的值 */
const rows = computed<GsOption[]>(() =>
  (props.modelValue ?? []).map((o) => ({
    label: String(o?.label ?? o?.text ?? ''),
    value: String(o?.value ?? ''),
    score: Number(o?.score ?? 0) || 0
  }))
);

const emitRows = (next: GsOption[]) => emit('update:modelValue', next);

const move = (i: number, d: number) => {
  const next = [...rows.value];
  const j = i + d;
  if (j < 0 || j >= next.length) return;
  [next[i], next[j]] = [next[j], next[i]];
  emitRows(next);
};
</script>

<style scoped>
.gs-opts { min-width: 0; container-type: inline-size; }
.gs-opts__row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 7em) auto;
  align-items: center;
  gap: var(--space-1);
  margin-bottom: var(--space-2);
}
.gs-opts__row :deep(.el-input), .gs-opts__score { width: 100%; min-width: 0; }
.gs-opts__actions { display: flex; align-items: center; gap: var(--space-2); }
.gs-opts__actions :deep(.el-button + .el-button) { margin-left: 0; }
.gs-opts__head { color: var(--el-text-color-secondary); font-size: var(--fs-meta, var(--el-font-size-small)); margin: var(--space-1) 0 var(--space-2); line-height: var(--lh-meta, 1.5); }
/* 过窄时让操作独占下一行，保留文字与分值输入宽度。 */
@container (max-width: 16em) {
  .gs-opts__row { grid-template-columns: minmax(0, 1fr) minmax(0, 7em); }
  .gs-opts__actions { grid-column: 1 / -1; justify-content: flex-end; }
}
</style>
