<template>
  <SurfaceCard tier="lowest" class="stat-tile">
    <span class="label">{{ label }}</span>
    <span class="value">{{ value }}</span>
    <span v-if="hint" class="hint">{{ hint }}</span>
  </SurfaceCard>
</template>

<script setup lang="ts">
import SurfaceCard from './SurfaceCard.vue'

defineProps<{
  label: string
  value: string | number
  hint?: string
}>()
</script>

<style scoped>
.stat-tile {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}
.label {
  font-size: var(--fs-small);
  color: var(--text-muted);
  font-weight: 500;
}
.value {
  font-size: var(--fs-h1);
  font-weight: 700;
  color: var(--text-primary);
  line-height: var(--lh-tight);
}
.hint {
  font-size: var(--fs-caption);
  color: var(--text-muted);
}
@media (max-width: 767px) {
  .stat-tile { padding: var(--space-3) var(--space-4); }
  .value { font-size: var(--fs-h2); }
}
</style>
