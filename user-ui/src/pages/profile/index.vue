<template>
  <div class="profile-page">
    <SurfaceCard tier="lowest" class="hero-card">
      <div class="avatar">{{ initial }}</div>
      <div class="hero-info">
        <h1>{{ profile?.nickName || '访问员' }}</h1>
        <span class="tag">{{ authStatusText }}</span>
      </div>
    </SurfaceCard>

    <SurfaceCard tier="lowest">
      <SectionHeader title="账号信息" />
      <van-cell-group :border="false">
        <van-cell title="昵称" :value="profile?.nickName || '—'" />
        <van-cell title="手机号" :value="maskMobile(profile?.mobile)" />
        <van-cell title="邮箱" :value="profile?.email || '—'" />
        <van-cell title="认证状态" :value="authStatusText" />
        <template v-if="profile?.authStatus === 'verified'">
          <van-cell title="姓名" :value="profile.realName || '—'" />
          <van-cell title="身份证号" :value="profile.idCard || '—'" />
          <van-cell title="所在地" :value="profile.city || '—'" />
        </template>
      </van-cell-group>
      <div v-if="needVerify" class="verify-tip">
        <p v-if="profile?.authStatus === 'rejected'" class="reject-reason">
          驳回原因：{{ profile.authRejectReason || '—' }}
        </p>
        <p v-if="profile?.examRequired" class="exam-tip">先通过通识考试，才能提交实名认证</p>
        <van-button round block type="primary" @click="router.push(profile?.examRequired ? '/exams/global' : '/verify')">
          {{ profile?.examRequired ? '去考试' : '去认证' }}
        </van-button>
      </div>
    </SurfaceCard>

    <SurfaceCard tier="lowest">
      <van-cell-group :border="false">
        <van-cell title="我的收入" is-link to="/income" />
      </van-cell-group>
    </SurfaceCard>

    <van-button round block class="logout-btn" @click="handleLogout">退出登录</van-button>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import SectionHeader from '@/components/common/SectionHeader.vue'
import { useAuthStore } from '@/stores/auth'
import type { AuthStatus } from '@/api/auth'
import { maskMobile } from '@/utils/validate'

const router = useRouter()
const authStore = useAuthStore()

const AUTH_STATUS_TEXT: Record<AuthStatus, string> = {
  registered: '已注册',
  pending: '待审核',
  verified: '已认证',
  rejected: '已驳回'
}

const profile = computed(() => authStore.userInfo)
const authStatusText = computed(() => {
  const s = profile.value?.authStatus
  return (s && AUTH_STATUS_TEXT[s]) || '—'
})
const needVerify = computed(() => {
  const s = profile.value?.authStatus
  return s === 'registered' || s === 'rejected'
})
const initial = computed(() => String(profile.value?.nickName || 'U').slice(0, 1).toUpperCase())

function handleLogout() {
  authStore.logout()
  router.replace('/login')
}

onMounted(() => {
  // 路由守卫已加载过；刷新资料以拿到最新认证状态
  authStore.fetchUserInfo().catch(() => {})
})
</script>

<style scoped>
.profile-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
}
.hero-card {
  display: flex;
  align-items: center;
  gap: var(--space-4);
}
.avatar {
  width: 64px;
  height: 64px;
  flex-shrink: 0;
  border-radius: 50%;
  background: var(--color-primary);
  color: var(--color-on-primary);
  display: grid;
  place-items: center;
  font-size: var(--fs-h2);
  font-weight: 700;
}
.hero-info {
  min-width: 0;
}
.hero-info h1 {
  font-size: var(--fs-h3);
  font-weight: 700;
  color: var(--text-primary);
  margin: 0 0 var(--space-2);
  overflow-wrap: anywhere;
}
.tag {
  font-size: var(--fs-caption);
  padding: 3px 10px;
  border-radius: var(--radius-full);
  font-weight: 500;
  background: var(--color-primary-soft);
  color: var(--color-primary);
}
.verify-tip {
  margin-top: var(--space-4);
}
.reject-reason {
  margin: 0 0 var(--space-3);
  font-size: var(--fs-small);
  color: var(--color-danger);
  overflow-wrap: anywhere;
}
.exam-tip {
  margin: 0 0 var(--space-3);
  font-size: var(--fs-small);
  color: var(--text-secondary);
}
.logout-btn {
  height: var(--touch-min);
  border: 0;
  background: var(--color-danger-soft);
  color: var(--color-danger);
}
@media (max-width: 767px) {
  .profile-page { gap: var(--space-3); padding: var(--space-3); }
}
</style>
