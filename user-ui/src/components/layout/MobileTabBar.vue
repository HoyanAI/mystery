<template>
  <nav class="mobile-tab-bar">
    <router-link
      v-for="item in tabs"
      :key="item.to"
      :to="item.to"
      class="tab"
      :class="{ active: isActive(item.to) }"
    >
      <van-icon :name="item.icon" class="tab-icon" />
      <span class="tab-label">{{ item.label }}</span>
    </router-link>
  </nav>
</template>

<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()

const tabs = [
  { to: '/', label: '首页', icon: 'wap-home-o' },
  { to: '/profile', label: '我的', icon: 'user-o' }
]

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
  grid-template-columns: repeat(2, 1fr);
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
