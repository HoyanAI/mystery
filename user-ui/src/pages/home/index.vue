<template>
  <div class="home-page">
    <van-notice-bar
      v-if="needVerify"
      class="verify-notice"
      left-icon="info-o"
      text="完成实名认证后才能填写任务问卷"
      mode="link"
      @click="router.push('/verify')"
    />
    <SurfaceCard tier="lowest" class="placeholder-card">
      <SectionHeader title="首页" subtitle="神秘访客" />
      <van-empty description="我的任务将在这里显示" />
    </SurfaceCard>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import SectionHeader from '@/components/common/SectionHeader.vue'

const router = useRouter()
const authStore = useAuthStore()
const needVerify = computed(() => {
  const s = authStore.userInfo?.authStatus
  return s === 'registered' || s === 'rejected'
})
</script>

<style scoped>
.home-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
}
.verify-notice { border-radius: var(--radius-md); }
.placeholder-card { padding: 28px; }
@media (max-width: 767px) {
  .home-page { padding: 12px; }
  .placeholder-card { padding: 18px; }
}
</style>
