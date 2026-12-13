<template>
  <header class="section-header">
    <div class="text">
      <h2>{{ title }}</h2>
      <p v-if="subtitle">{{ subtitle }}</p>
    </div>
    <div v-if="$slots.actions" class="actions">
      <slot name="actions" />
    </div>
  </header>
</template>

<script setup lang="ts">
defineProps<{ title: string; subtitle?: string }>()
</script>

<style scoped>
.section-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: var(--space-4);
  margin-bottom: var(--space-4);
}
.text h2 {
  font-size: var(--fs-h2);
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
  line-height: var(--lh-tight);
}
.text p {
  font-size: var(--fs-small);
  color: var(--text-muted);
  margin: 4px 0 0;
}
.actions {
  display: flex;
  gap: var(--space-2);
  flex-shrink: 0;
}
@media (max-width: 767px) {
  .section-header { margin-bottom: var(--space-3); }
  .text h2 { font-size: var(--fs-lead); }
}
</style>
