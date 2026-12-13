<template>
  <div class="home-page">
    <SurfaceCard tier="lowest" class="placeholder-card">
      <SectionHeader title="首页" subtitle="神秘访客" />
      <van-empty description="我的任务将在这里显示" />
    </SurfaceCard>
  </div>
</template>

<script setup lang="ts">
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import SectionHeader from '@/components/common/SectionHeader.vue'
</script>

<style scoped>
.home-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
}
.placeholder-card { padding: 28px; }
@media (max-width: 767px) {
  .home-page { padding: 12px; }
  .placeholder-card { padding: 18px; }
}
</style>
