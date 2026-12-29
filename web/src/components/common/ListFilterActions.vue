<template>
  <el-form-item class="filter-actions">
    <el-button :type="expanded ? 'primary' : 'default'" :plain="expanded" :aria-expanded="expanded" :aria-controls="id" @click="expanded = !expanded">
      更多筛选{{ count ? '（' + count + '）' : '' }}
      <el-icon><ArrowUp v-if="expanded" /><ArrowDown v-else /></el-icon>
    </el-button>
    <slot />
  </el-form-item>
  <div v-show="expanded" :id="id" class="more-filters">
    <slot name="more" />
  </div>
</template>

<script setup lang="ts">
import { ref, useId, watch } from 'vue';
import { ArrowDown, ArrowUp } from '@element-plus/icons-vue';

const props = defineProps<{ values?: unknown[]; loading?: boolean; appliedCount?: number }>();
const expanded = ref(false);
const id = useId();
const count = ref(0);

// 只在发起查询时记录条件，避免把编辑中的值计入结果。日期范围算一项，0 和 false 也是有效条件。
const hasValue = (value: unknown): boolean => (Array.isArray(value) ? value.some(hasValue) : value !== undefined && value !== null && value !== '');

watch(
  () => [props.loading, props.appliedCount] as const,
  ([loading, appliedCount]) => {
    if (appliedCount != null) count.value = appliedCount;
    else if (loading && props.values) count.value = props.values.filter(hasValue).length;
  },
  { immediate: true }
);
</script>
