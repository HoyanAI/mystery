<template>
  <div class="gs-opts">
    <div v-for="(o, i) in rows" :key="o.value || i" class="gs-opts__row">
      <el-input :model-value="o.label" size="small" placeholder="选项文字" maxlength="200" @update:model-value="(v: string) => emitRows(renameOption(rows, i, v))" />
      <el-input-number
        :model-value="o.score"
        size="small"
        :min="0"
        :max="10000"
        :precision="2"
        :step="1"
        :controls="false"
        class="gs-opts__score"
        @update:model-value="(v: number | undefined) => emitRows(setOptionScore(rows, i, v ?? 0))"
      />
      <el-button size="small" link :disabled="i === 0" @click="move(i, -1)">上</el-button>
      <el-button size="small" link :disabled="i === rows.length - 1" @click="move(i, 1)">下</el-button>
      <el-button size="small" link type="danger" @click="emitRows(removeOption(rows, i))">删</el-button>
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
.gs-opts__row { display: flex; align-items: center; gap: 4px; margin-bottom: 6px; }
.gs-opts__score { width: 70px; flex: none; }
.gs-opts__head { color: var(--el-text-color-secondary); font-size: 12px; margin: 4px 0 8px; line-height: 1.5; }
</style>
