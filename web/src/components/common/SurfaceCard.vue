<template>
  <div class="surface-card" :class="[`tier-${tier}`, { 'no-pad': noPad }]">
    <slot />
  </div>
</template>
<script setup lang="ts">
withDefaults(defineProps<{ tier?: 'lowest' | 'low' | 'base'; noPad?: boolean }>(),
  { tier: 'lowest', noPad: false })
</script>
<style scoped>
.surface-card {
  background: var(--surface-container-lowest);
  border-radius: var(--radius-lg);
  box-shadow: var(--elev-1);
  padding: var(--space-5);
  transition: box-shadow 0.2s;
}
.surface-card.tier-low { background: var(--surface-container-low); }
.surface-card.tier-base { background: var(--surface-container); }
.surface-card.no-pad { padding: 0; }
</style>
