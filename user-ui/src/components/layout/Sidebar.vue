<template>
  <aside class="shell-sidebar">
    <div class="brand">
      <div class="logo">
        <img :src="displayLogoUrl" alt="logo" />
      </div>
      <span class="brand-name">{{ brandName }}</span>
    </div>

    <nav class="nav">
      <router-link
        v-for="item in navItems"
        :key="item.to"
        :to="item.to"
        class="nav-item"
        :class="{ active: isActive(item.to) }"
      >
        <van-icon :name="item.icon" class="icon" :aria-hidden="true" />
        <span class="label">{{ item.label }}</span>
        <van-badge v-if="item.badge" class="nav-badge" :content="item.badge" />
      </router-link>
    </nav>

    <div class="account-section" v-if="authStore.userInfo">
      <div class="account" @click="menuOpen = !menuOpen" role="button" tabindex="0">
        <div class="avatar" :style="avatarStyle">
          {{ initial }}
        </div>
        <div class="meta">
          <div class="name">{{ authStore.userInfo.nickName || '访问员' }}</div>
          <div class="role">访问员</div>
        </div>
        <span class="account-caret">▾</span>
      </div>
      <div v-if="menuOpen" class="account-menu">
        <button @click="goProfile">
          <van-icon name="user-o" />
          <span>个人中心</span>
        </button>
        <button @click="doLogout" class="logout">
          <van-icon name="revoke" />
          <span>退出登录</span>
        </button>
      </div>
    </div>
  </aside>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useInvitationStore } from '@/stores/invitation'
import { useTaskStore } from '@/stores/task'
import defaultLogo from '@/assets/logo2.svg'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const invitationStore = useInvitationStore()
const taskStore = useTaskStore()
const menuOpen = ref(false)

const brandName = '神秘访客'
const displayLogoUrl = defaultLogo

onMounted(() => {
  // 首页、邀请页和任务列表已自行刷新对应数据。
  if (route.path !== '/' && !route.path.startsWith('/invitations')) {
    invitationStore.refresh().catch(() => {})
  }
  if (route.path !== '/tasks') taskStore.refresh().catch(() => {})
})

const navItems = computed(() => [
  { to: '/', label: '首页', icon: 'wap-home-o', badge: 0 },
  { to: '/invitations', label: '邀请', icon: 'envelop-o', badge: invitationStore.pendingCount },
  { to: '/tasks', label: '任务', icon: 'orders-o', badge: taskStore.returnedCount },
  { to: '/profile', label: '我的', icon: 'user-o', badge: 0 }
])

function isActive(to: string) {
  if (to === '/') return route.path === '/'
  return route.path === to || route.path.startsWith(to + '/')
}

const initial = computed(() => {
  const name = authStore.userInfo?.nickName || 'U'
  return String(name).slice(0, 1).toUpperCase()
})
const avatarStyle = computed(() => ({}))

function goProfile() {
  menuOpen.value = false
  router.push('/profile')
}

function doLogout() {
  menuOpen.value = false
  authStore.logout()
  router.push('/login')
}
</script>

<style scoped>
.shell-sidebar {
  display: flex;
  flex-direction: column;
  height: 100vh;
  padding: var(--space-5) var(--space-4);
  background: var(--surface-container-lowest);
  box-shadow: var(--elev-1);
  position: sticky;
  top: 0;
}
.brand {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding: 0 var(--space-2);
  margin-bottom: var(--space-6);
  min-width: 0;
}
.logo {
  width: auto;
  height: auto;
  max-width: 120px;
  max-height: 32px;
  flex-shrink: 0;
  overflow: hidden;
}
.logo img {
  width: auto;
  height: auto;
  max-width: 100%;
  max-height: 32px;
  object-fit: contain;
  display: block;
}
.brand-name {
  font-size: var(--fs-h3);
  font-weight: 600;
  color: var(--text-primary);
  letter-spacing: -0.01em;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.nav {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1;
  overflow-y: auto;
}
.nav-item {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding: 10px var(--space-3);
  border-radius: var(--radius-md);
  color: var(--text-secondary);
  text-decoration: none;
  font-size: var(--fs-small);
  font-weight: 500;
  transition: background 0.15s ease, color 0.15s ease;
}
@media (hover: hover) {
  .nav-item:hover {
  background: var(--surface-container-low);
  color: var(--text-primary);
}
}
.nav-item.active {
  background: var(--surface-container);
  color: var(--color-primary);
}
.nav-badge {
  margin-left: auto;
}
.nav-item .icon {
  width: 20px;
  text-align: center;
  opacity: 0.85;
  font-size: var(--fs-lead);
}
.account-section {
  position: relative;
}
.account {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--surface-container-low);
  cursor: pointer;
  transition: background 0.15s;
}
@media (hover: hover) {
  .account:hover {
  background: var(--surface-container);
}
}
.avatar {
  width: 36px;
  height: 36px;
  flex-shrink: 0;
  border-radius: var(--radius-full);
  background: var(--color-primary-container);
  color: var(--color-on-primary);
  display: grid;
  place-items: center;
  font-weight: 600;
}
.account .meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  flex: 1;
}
.account .name {
  font-size: var(--fs-small);
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.account .role {
  font-size: var(--fs-caption);
  color: var(--text-muted);
}
.account-caret {
  font-size: var(--fs-caption);
  color: var(--text-muted);
  flex-shrink: 0;
}
.account-menu {
  position: absolute;
  left: 0;
  right: 0;
  bottom: calc(100% + 6px);
  background: var(--surface-container-lowest);
  box-shadow: var(--elev-2);
  border-radius: var(--radius-md);
  padding: 4px;
  display: flex;
  flex-direction: column;
}
.account-menu button {
  display: flex;
  align-items: center;
  gap: 8px;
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
  .account-menu button:hover {
  background: var(--surface-container-low);
}
}
.account-menu button.logout {
  color: var(--color-danger);
}
</style>
