<template>
  <div class="gs-opts">
    <div class="gs-opts__columns">
      <span>选项文字</span>
      <span>分值</span>
      <span>操作</span>
    </div>
    <div v-for="(o, i) in rows" :key="o.value || i" class="gs-opts__row">
      <el-input :model-value="o.label" size="default" placeholder="选项文字" :aria-label="`第 ${i + 1} 个选项文字`" maxlength="200" @update:model-value="(v: string) => emitRows(renameOption(rows, i, v))" />
      <el-input-number
        :model-value="o.score"
        size="default"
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
        <el-button size="small" link :icon="Top" title="上移选项" :aria-label="`上移第 ${i + 1} 个选项`" :disabled="i === 0" @click="move(i, -1)" />
        <el-button size="small" link :icon="Bottom" title="下移选项" :aria-label="`下移第 ${i + 1} 个选项`" :disabled="i === rows.length - 1" @click="move(i, 1)" />
        <el-button size="small" link class="gs-opts__delete" :icon="Delete" :title="rows.length <= MIN_CHOICE_OPTIONS ? '至少保留两个选项' : '删除选项'" :aria-label="`删除第 ${i + 1} 个选项`" :disabled="rows.length <= MIN_CHOICE_OPTIONS" @click="emitRows(removeOption(rows, i))" />
      </div>
    </div>
    <el-button size="default" type="primary" link aria-label="添加选项" title="选项标识自动生成，改文字后保持不变。" :icon="Plus" @click="emitRows(addOption(rows))">添加选项</el-button>
    <div v-if="rows.length < MIN_CHOICE_OPTIONS" class="gs-opts__error" role="alert">请至少添加两个选项</div>
  </div>
</template>

<script setup lang="ts">
import { Bottom, Delete, Plus, Top } from '@element-plus/icons-vue';
import { GsOption, MIN_CHOICE_OPTIONS, addOption, removeOption, renameOption, setOptionScore } from '../schema/convert';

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
.gs-opts__row, .gs-opts__columns {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 7em) calc(3 * var(--control-height-sm) + 2 * var(--space-1));
  align-items: center;
  gap: var(--space-2);
  margin-bottom: var(--space-2);
}
.gs-opts__columns { color: var(--el-text-color-regular); }
.gs-opts__columns > :not(:first-child) { text-align: center; }
.gs-opts__row :deep(.el-input), .gs-opts__score { width: 100%; min-width: 0; }
.gs-opts__actions { display: flex; align-items: center; justify-content: center; gap: var(--space-1); }
.gs-opts__actions :deep(.el-button) { width: var(--control-height-sm); min-height: var(--control-height-sm); }
.gs-opts__actions :deep(.el-button + .el-button) { margin-left: 0; }
.gs-opts__delete:is(:hover, :focus-visible) { color: var(--el-color-danger-dark-2); }
.gs-opts__error { color: var(--el-color-danger); }
/* 过窄时让操作独占下一行，保留文字与分值输入宽度。 */
@container (max-width: 18em) {
  .gs-opts__row, .gs-opts__columns { grid-template-columns: minmax(0, 1fr) minmax(0, 7em); }
  .gs-opts__columns > :last-child { display: none; }
  .gs-opts__actions { grid-column: 1 / -1; justify-content: flex-end; }
}
</style>
