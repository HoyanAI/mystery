<template>
  <div class="surface-card" :class="[`tier-${tier}`, { 'is-clickable': clickable, 'no-pad': noPad }]">
    <slot />
  </div>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    tier?: 'lowest' | 'low' | 'base' | 'high'
    clickable?: boolean
    noPad?: boolean
  }>(),
  { tier: 'low', clickable: false, noPad: false }
)
</script>

<style scoped>
.surface-card {
  border-radius: var(--radius-lg);
  padding: var(--space-5);
  box-shadow: var(--elev-1);
  background: var(--surface-container-low);
  transition: box-shadow 0.2s ease, transform 0.2s ease;
}
.surface-card.tier-lowest {
  background: var(--surface-container-lowest);
}
.surface-card.tier-low {
  background: var(--surface-container-low);
}
.surface-card.tier-base {
  background: var(--surface-container);
}
.surface-card.tier-high {
  background: var(--surface-container-high);
}
.surface-card.no-pad {
  padding: 0;
}
.surface-card.is-clickable {
  cursor: pointer;
}
@media (hover: hover) {
  .surface-card.is-clickable:hover {
  box-shadow: var(--elev-2);
  transform: translateY(-1px);
}
}
</style>
