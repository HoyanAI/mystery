<template>
  <div class="home-page">
    <van-notice-bar
      v-if="needVerify"
      class="verify-notice"
      left-icon="info-o"
      :text="examRequired ? '先通过通识考试，再提交实名认证' : '完成实名认证后才能填写任务问卷'"
      mode="link"
      @click="router.push(examRequired ? '/exams/global' : '/verify')"
    />
    <SurfaceCard
      v-for="e in examCards"
      :key="e.target"
      tier="lowest"
      clickable
      class="invite-card"
      @click="router.push(`/exams/${e.target}`)"
    >
      <div class="invite-row">
        <van-icon name="records-o" class="invite-icon" />
        <span class="invite-text">
          {{ e.tenantName || '品牌' }} · {{ e.roundName || e.paperName }}
          <small class="exam-sub">项目考试</small>
        </span>
        <van-tag :type="examStateTag(e.state)" plain round>{{ examStateText[e.state] }}</van-tag>
        <van-icon name="arrow" class="invite-arrow" />
      </div>
    </SurfaceCard>
    <SurfaceCard
      v-if="invitationStore.pendingCount > 0"
      tier="lowest"
      clickable
      class="invite-card"
      @click="router.push('/invitations')"
    >
      <div class="invite-row">
        <van-icon name="envelop-o" class="invite-icon" />
        <span class="invite-text">你有 {{ invitationStore.pendingCount }} 条待回复的邀请</span>
        <van-icon name="arrow" class="invite-arrow" />
      </div>
    </SurfaceCard>
    <SurfaceCard
      v-if="pendingTotal && hasPending(pendingTotal)"
      tier="lowest"
      clickable
      class="invite-card"
      @click="router.push('/income')"
    >
      <div class="invite-row">
        <van-icon name="balance-o" class="invite-icon" />
        <span class="invite-text">待结算收入 {{ formatMoney(pendingTotal) }}</span>
        <van-icon name="arrow" class="invite-arrow" />
      </div>
    </SurfaceCard>
    <SurfaceCard tier="lowest" class="placeholder-card">
      <SectionHeader title="首页" subtitle="神秘访客" />
      <van-empty description="我的任务将在这里显示" />
    </SurfaceCard>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useInvitationStore } from '@/stores/invitation'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import SectionHeader from '@/components/common/SectionHeader.vue'
import { getSettlements } from '@/api/settlement'
import { formatMoney, hasPending } from '@/utils/income'
import { listExams, type ExamVo } from '@/api/exam'
import { examNeedsAttention, examStateTag, examStateText } from '@/utils/exam'

const router = useRouter()
const authStore = useAuthStore()
const invitationStore = useInvitationStore()
const pendingTotal = ref('')
const exams = ref<ExamVo[]>([])
onMounted(() => {
  // 每次回到首页都刷新资料，拿到最新的考试要求
  authStore.fetchUserInfo().catch(() => {})
  // 考试接口失败不影响首页其他内容
  listExams(true)
    .then((res: any) => { exams.value = res.data || [] })
    .catch(() => {})
  invitationStore.refresh().catch(() => {})
  getSettlements()
    .then((res: any) => { pendingTotal.value = res.data?.pendingTotal ?? '' })
    .catch(() => {})
})
const examRequired = computed(() => !!authStore.userInfo?.examRequired)
/** 项目考试，每个轮次一张卡片；通识考试走上面的提示条 */
const examCards = computed(() => exams.value.filter(e => e.target !== 'global' && examNeedsAttention(e.state)))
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
.invite-row { display: flex; align-items: center; gap: var(--space-3); }
.invite-icon { font-size: var(--fs-h2); color: var(--color-primary); }
.invite-text { flex: 1; font-size: var(--fs-body); font-weight: 600; color: var(--text-primary); }
.invite-arrow { color: var(--text-muted); }
.exam-sub { display: block; font-size: var(--fs-caption); font-weight: 400; color: var(--text-muted); }
@media (max-width: 767px) {
  .home-page { padding: 12px; }
  .placeholder-card { padding: 18px; }
}
</style>
