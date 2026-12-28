<template>
  <svg class="sparkline" viewBox="0 0 60 22" preserveAspectRatio="none">
    <polyline v-if="path" :points="path" fill="none" :stroke="color" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
  </svg>
</template>

<script setup lang="ts">
import { computed } from 'vue';

const props = withDefaults(
  defineProps<{
    points?: number[];
    color?: string;
    width?: number;
    height?: number;
  }>(),
  {
    points: () => [],
    color: 'var(--color-primary)',
    width: 60,
    height: 22
  }
);

const path = computed(() => {
  const pts = props.points ?? [];
  if (pts.length < 2) return '';
  const max = Math.max(...pts, 1);
  const min = Math.min(...pts, 0);
  const range = max - min || 1;
  const stepX = props.width / (pts.length - 1);
  const padY = 3;
  const usableH = props.height - padY * 2;
  return pts
    .map((v, i) => {
      const x = i * stepX;
      const y = padY + usableH - ((v - min) / range) * usableH;
      return `${x.toFixed(1)},${y.toFixed(1)}`;
    })
    .join(' ');
});
</script>

<style scoped>
.sparkline {
  width: 60px;
  height: 22px;
  display: block;
}
</style>
