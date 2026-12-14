<template>
  <nav class="mobile-tab-bar">
    <router-link
      v-for="item in tabs"
      :key="item.to"
      :to="item.to"
      class="tab"
      :class="{ active: isActive(item.to) }"
    >
      <van-badge :content="item.badge" :show-zero="false" :offset="[-2, 2]">
        <van-icon :name="item.icon" class="tab-icon" />
      </van-badge>
      <span class="tab-label">{{ item.label }}</span>
    </router-link>
  </nav>
</template>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useInvitationStore } from '@/stores/invitation'
import { useTaskStore } from '@/stores/task'

const route = useRoute()
const invitationStore = useInvitationStore()
const taskStore = useTaskStore()

onMounted(() => {
  // 徽标取数失败不影响导航
  invitationStore.refresh().catch(() => {})
  taskStore.refresh().catch(() => {})
})

const tabs = computed(() => [
  { to: '/', label: '首页', icon: 'wap-home-o', badge: 0 },
  { to: '/invitations', label: '邀请', icon: 'envelop-o', badge: invitationStore.pendingCount },
  { to: '/tasks', label: '任务', icon: 'orders-o', badge: taskStore.returnedCount },
  { to: '/profile', label: '我的', icon: 'user-o', badge: 0 }
])

function isActive(to: string) {
  if (to === '/') return route.path === '/'
  return route.path === to || route.path.startsWith(to + '/')
}
</script>

<style scoped>
.mobile-tab-bar {
  position: fixed;
  bottom: 0;
  left: 0;
  right: 0;
  height: calc(var(--tabbar-height) + env(safe-area-inset-bottom));
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  background: var(--surface-container-lowest);
  box-shadow: 0 -2px 12px rgba(10, 14, 24, 0.05);
  padding-bottom: env(safe-area-inset-bottom);
  z-index: 100;
}
.tab {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  text-decoration: none;
  color: var(--text-muted);
  font-size: var(--fs-caption);
  font-weight: 500;
  min-width: 0;
}
.tab.active {
  color: var(--color-primary);
}
.tab-icon {
  font-size: var(--fs-h2);
  line-height: 1;
}
.tab-label {
  font-size: var(--fs-caption);
  white-space: nowrap;
}
</style>
