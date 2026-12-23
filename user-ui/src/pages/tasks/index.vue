<template>
  <div class="tasks-page">
    <van-tabs v-model:active="tab" class="tabs" shrink>
      <van-tab v-for="t in tabs" :key="t.name" :name="t.name" :title="t.title" />
    </van-tabs>

    <van-loading v-if="loading && !store.loaded" class="loading" vertical>加载中</van-loading>
    <van-empty v-else-if="failed" description="任务加载失败">
      <van-button round size="small" @click="refresh()">重试</van-button>
    </van-empty>
    <van-empty v-else-if="rows.length === 0" description="暂无任务" />
    <div v-else class="list">
      <SurfaceCard
        v-for="item in rows"
        :key="item.taskId"
        tier="lowest"
        clickable
        @click="router.push(`/tasks/${item.taskId}`)"
      >
        <div class="head">
          <span v-if="!isReleased(item)" class="brand">{{ item.tenantName }}</span>
          <van-tag :type="visitorStatusTag(item.visitorStatus)" plain round>
            {{ taskStatusText(item) }}
          </van-tag>
        </div>
        <div class="store">{{ item.storeName }}</div>
        <div class="meta">
          <span v-if="!isReleased(item) && item.city">{{ item.city }}</span>
          <span class="price">{{ isReleased(item) ? '金额' : '单价' }} ¥{{ item.finalPrice }}</span>
        </div>
        <div class="meta"><span v-if="!isReleased(item)">{{ item.roundName }} · </span>{{ item.startDate }} 至 {{ item.endDate }}</div>
        <div v-if="item.visitorStatus === 'returned' && item.returnReason" class="reason">
          退回原因：{{ item.returnReason }}
        </div>
      </SurfaceCard>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useTaskStore } from '@/stores/task'
import type { VisitorStatus } from '@/api/task'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import { isReleased, taskStatusText, visitorStatusTag, visitorStatusText } from '@/utils/task'
import { useTaskRefresh } from '@/composables/useTaskRefresh'

const router = useRouter()
const store = useTaskStore()
const tab = ref<VisitorStatus>('doing')
const loading = ref(false)
const failed = ref(false)

const count = (s: VisitorStatus) => store.list.filter(t => t.visitorStatus === s).length
const tabs = computed(() =>
  (['ready', 'doing', 'returned', 'submitted'] as VisitorStatus[]).map(s => ({
    name: s,
    title: count(s) > 0 ? `${visitorStatusText[s]} (${count(s)})` : visitorStatusText[s]
  }))
)
const rows = computed(() => store.list.filter(t => t.visitorStatus === tab.value))

async function refresh(initial = false) {
  if (loading.value) return
  loading.value = true
  try {
    await store.refresh()
    failed.value = false
    if (!initial) return
    // 默认停在第一个有任务的分段，优先看需要处理的
    const first = (['returned', 'doing', 'ready', 'submitted'] as VisitorStatus[]).find(s => count(s) > 0)
    if (first) tab.value = first
  } catch {
    failed.value = true
    store.reset()
  } finally {
    loading.value = false
  }
}

onMounted(() => refresh(true))
useTaskRefresh(refresh, () => tab.value === 'submitted' && rows.value.some(t => !isReleased(t)))
</script>

<style scoped>
.tasks-page {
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
.reason { margin-top: var(--space-2); font-size: var(--fs-small); color: var(--color-danger); font-weight: 600; }
@media (min-width: 768px) {
  .tasks-page { max-width: 720px; margin: 0 auto; padding: var(--space-5); }
}
</style>
