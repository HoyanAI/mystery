<template>
  <div class="invitations-page">
    <van-tabs v-model:active="tab" class="tabs" shrink>
      <van-tab name="sent" :title="pendingTitle" />
      <van-tab name="all" title="全部" />
    </van-tabs>

    <van-loading v-if="loading && !store.loaded" class="loading" vertical>加载中</van-loading>
    <van-empty
      v-else-if="rows.length === 0"
      :description="tab === 'sent' ? '暂无待回复的邀请' : '暂无邀请'"
    />
    <div v-else class="list">
      <SurfaceCard
        v-for="item in rows"
        :key="item.invitationId"
        tier="lowest"
        clickable
        @click="router.push(`/invitations/${item.invitationId}`)"
      >
        <div class="head">
          <span class="brand">{{ item.tenantName }}</span>
          <van-tag :type="statusTag(item.status)" plain round>{{ statusText(item.status) }}</van-tag>
        </div>
        <div class="store">{{ item.storeName }}</div>
        <div class="meta">
          <span v-if="item.city">{{ item.city }}</span>
          <span class="price">单价 ¥{{ item.finalPrice }}</span>
        </div>
        <div class="meta">{{ item.roundName }} · {{ item.startDate }} 至 {{ item.endDate }}</div>
        <div v-if="item.status === 'sent'" class="countdown" :class="{ urgent: isUrgent(item.expireTime, now) }">
          {{ countdownText(item.expireTime, now) }}
        </div>
      </SurfaceCard>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useInvitationStore } from '@/stores/invitation'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import {
  canRespond,
  countdownText,
  invitationStatusTag as statusTag,
  invitationStatusText as statusText,
  isUrgent
} from '@/utils/invitation'

const router = useRouter()
const store = useInvitationStore()
const tab = ref<'sent' | 'all'>('sent')
const loading = ref(false)
const now = ref(Date.now())
let timer: ReturnType<typeof setInterval> | undefined

// “待回复”：状态为 sent 且未过期；已过期但尚未被定时任务转状态的邀请只在“全部”里显示
const rows = computed(() =>
  tab.value === 'sent' ? store.list.filter(i => canRespond(i, now.value)) : store.list
)
const pendingTitle = computed(() => (store.pendingCount > 0 ? `待回复 (${store.pendingCount})` : '待回复'))

onMounted(async () => {
  timer = setInterval(() => { now.value = Date.now() }, 30000)
  loading.value = true
  try {
    await store.refresh()
  } finally {
    loading.value = false
  }
})
onBeforeUnmount(() => clearInterval(timer))
</script>

<style scoped>
.invitations-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-3);
}
.loading { padding: var(--space-8) 0; }
.list { display: flex; flex-direction: column; gap: var(--space-3); }
.head { display: flex; justify-content: space-between; align-items: center; gap: var(--space-3); }
.brand { font-size: var(--fs-small); color: var(--text-muted); }
.store { font-size: var(--fs-lead); font-weight: 600; color: var(--text-primary); margin: var(--space-2) 0; }
.meta { display: flex; gap: var(--space-3); font-size: var(--fs-small); color: var(--text-secondary); margin-top: var(--space-1); }
.price { color: var(--color-primary); font-weight: 600; }
.countdown { margin-top: var(--space-2); font-size: var(--fs-small); color: var(--text-muted); }
.countdown.urgent { color: var(--color-danger); font-weight: 600; }
@media (min-width: 768px) {
  .invitations-page { max-width: 720px; margin: 0 auto; padding: var(--space-5); }
}
</style>
