<template>
  <header class="page-header">
    <div class="text">
      <h1>{{ title }}</h1>
      <p v-if="subtitle">{{ subtitle }}</p>
    </div>
    <div v-if="$slots.actions" class="actions"><slot name="actions" /></div>
  </header>
</template>
<script setup lang="ts">
defineProps<{ title: string; subtitle?: string }>()
</script>
<style scoped>
.page-header {
  display: flex; justify-content: space-between; align-items: flex-end;
  gap: var(--space-4); margin-bottom: var(--space-5);
}
.text h1 { font-size: 24px; font-weight: 600; color: var(--text-primary); margin: 0; letter-spacing: -0.01em; }
.text p { font-size: 13px; color: var(--text-muted); margin: 4px 0 0; }
.actions { display: flex; gap: 8px; flex-shrink: 0; }
</style>
