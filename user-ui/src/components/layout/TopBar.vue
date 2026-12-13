<template>
  <header class="shell-topbar">
    <div class="crumbs">
      <span class="crumb-title">{{ title }}</span>
    </div>

    <div class="right">
      <button class="icon-btn" type="button" aria-label="notifications">
        <span>◉</span>
      </button>
      <div class="menu-wrap" @mouseleave="open = false">
        <button class="user-btn" type="button" @click="open = !open">
          <span class="avatar">{{ initial }}</span>
          <span class="name">{{ displayName }}</span>
          <span class="caret">▾</span>
        </button>
        <div v-if="open" class="menu">
          <button @click="goProfile">个人中心</button>
          <button @click="doLogout">退出登录</button>
        </div>
      </div>
    </div>
  </header>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const open = ref(false)

const title = computed(() => (route.meta.title as string) || '')
const displayName = computed(
  () => authStore.userInfo?.user?.nickName || authStore.userInfo?.user?.userName || '用户'
)
const initial = computed(() => String(displayName.value).slice(0, 1).toUpperCase())

function goProfile() {
  open.value = false
  router.push('/profile')
}

function doLogout() {
  open.value = false
  authStore.logout()
  router.push('/login')
}
</script>

<style scoped>
.shell-topbar {
  height: 64px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 var(--space-6);
  background: var(--surface);
  position: sticky;
  top: 0;
  z-index: 10;
}
.crumbs {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
.crumb-title {
  font-size: var(--fs-h3);
  font-weight: 600;
  color: var(--text-primary);
  letter-spacing: -0.01em;
}
.right {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}
.icon-btn {
  width: 40px;
  height: 40px;
  border-radius: var(--radius-md);
  border: 0;
  background: var(--surface-container-lowest);
  color: var(--text-secondary);
  cursor: pointer;
  display: grid;
  place-items: center;
  box-shadow: var(--elev-1);
}
@media (hover: hover) {
  .icon-btn:hover {
  background: var(--surface-container-low);
}
}
.menu-wrap {
  position: relative;
}
.user-btn {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: 6px 12px 6px 6px;
  border-radius: var(--radius-full);
  border: 0;
  background: var(--surface-container-lowest);
  cursor: pointer;
  box-shadow: var(--elev-1);
}
@media (hover: hover) {
  .user-btn:hover {
  background: var(--surface-container-low);
}
}
.avatar {
  width: 28px;
  height: 28px;
  border-radius: var(--radius-full);
  background: var(--color-primary-container);
  color: var(--color-on-primary);
  display: grid;
  place-items: center;
  font-size: var(--fs-small);
  font-weight: 600;
}
.name {
  font-size: var(--fs-small);
  color: var(--text-primary);
}
.caret {
  font-size: var(--fs-caption);
  color: var(--text-muted);
}
.menu {
  position: absolute;
  right: 0;
  top: calc(100% + 6px);
  min-width: 160px;
  background: var(--surface-container-lowest);
  box-shadow: var(--elev-2);
  border-radius: var(--radius-md);
  padding: 6px;
  display: flex;
  flex-direction: column;
}
.menu button {
  background: transparent;
  border: 0;
  padding: 10px 12px;
  text-align: left;
  border-radius: var(--radius-sm);
  cursor: pointer;
  font-size: var(--fs-small);
  color: var(--text-primary);
}
@media (hover: hover) {
  .menu button:hover {
  background: var(--surface-container-low);
}
}
</style>
