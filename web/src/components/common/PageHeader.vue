<template>
  <header class="page-header">
    <div class="text">
      <div class="heading">
        <h1>{{ title }}</h1>
        <span v-if="total != null" class="total">· 共 {{ total }} {{ unit }}</span>
      </div>
      <p v-if="subtitle">{{ subtitle }}</p>
    </div>
    <div v-if="$slots.actions" class="actions"><slot name="actions" /></div>
  </header>
</template>
<script setup lang="ts">
withDefaults(defineProps<{ title: string; subtitle?: string; total?: number; unit?: string }>(), { unit: '条' });
</script>
<style scoped>
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-bottom: var(--space-3);
}
.heading {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: var(--space-2);
}
.total {
  color: var(--text-secondary);
  font-size: var(--fs-body);
  white-space: nowrap;
}
.text h1 {
  font-size: var(--fs-page-title);
  line-height: var(--lh-page-title);
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
  letter-spacing: -0.01em;
}
.text p {
  font-size: var(--fs-meta);
  color: var(--text-muted);
  margin: var(--space-1) 0 0;
}
.actions {
  display: flex;
  align-items: center;
  max-width: 100%;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: var(--space-2);
  margin-inline-start: auto;
}
.actions :deep(.el-button + .el-button) {
  margin-inline-start: 0;
}
</style>
