<template>
  <SurfaceCard tier="lowest" class="stat-tile">
    <span class="label">{{ label }}</span>
    <span class="value">{{ value }}</span>
    <span v-if="hint" class="hint">{{ hint }}</span>
    <div v-if="trend !== undefined" class="trend" :class="trend >= 0 ? 'up' : 'down'">
      {{ trend >= 0 ? '↑' : '↓' }} {{ Math.abs(trend) }}%
    </div>
  </SurfaceCard>
</template>
<script setup lang="ts">
import SurfaceCard from './SurfaceCard.vue'
defineProps<{ label: string; value: string | number; hint?: string; trend?: number }>()
</script>
<style scoped>
.stat-tile { display: flex; flex-direction: column; gap: 4px; position: relative; }
.label { font-size: 13px; color: var(--text-muted); font-weight: 500; }
.value { font-size: 28px; font-weight: 700; color: var(--text-primary); line-height: 1.1; }
.hint { font-size: 11px; color: var(--text-muted); }
.trend { position: absolute; top: 0; right: 0; font-size: 12px; font-weight: 600; padding: 2px 8px; border-radius: var(--radius-full); }
.trend.up { background: rgba(46, 125, 50, 0.12); color: var(--el-color-success); }
.trend.down { background: rgba(179, 38, 30, 0.12); color: var(--el-color-danger); }
</style>
