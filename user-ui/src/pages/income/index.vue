<template>
  <div class="income-page">
    <van-pull-refresh v-model="refreshing" @refresh="onRefresh">
      <div class="summary">
        <SurfaceCard tier="lowest" class="sum-card">
          <div class="sum-label">待结算</div>
          <div class="sum-value pending">{{ formatMoney(data.pendingTotal) }}</div>
        </SurfaceCard>
        <SurfaceCard tier="lowest" class="sum-card">
          <div class="sum-label">已出表合计</div>
          <div class="sum-value">{{ formatMoney(data.exportedTotal) }}</div>
        </SurfaceCard>
      </div>

      <van-tabs v-model:active="tab" class="tabs" shrink>
        <van-tab name="all" title="全部" />
        <van-tab name="pending" title="待结算" />
        <van-tab name="exported" title="已出表" />
      </van-tabs>

      <van-loading v-if="loading" class="loading" vertical>加载中</van-loading>
      <van-empty v-else-if="rows.length === 0" description="暂无收入记录" />
      <div v-else class="list">
        <SurfaceCard v-for="item in rows" :key="item.itemId" tier="lowest">
          <div class="head">
            <span class="brand">{{ item.brandName }}</span>
            <van-tag :type="statusTag(item.status)" plain round>{{ statusText(item.status) }}</van-tag>
          </div>
          <div class="store">{{ item.storeName }}</div>
          <div class="meta">{{ item.roundName }}</div>
          <div v-if="item.kind === 'compensation' && item.reason" class="meta reason">补偿原因：{{ item.reason }}</div>
          <div class="foot">
            <span class="time">{{ itemTime(item) }}</span>
            <span class="amount">
              <van-tag v-if="item.kind === 'compensation'" type="warning" round class="kind">补偿</van-tag>
              {{ formatMoney(item.amount) }}
            </span>
          </div>
        </SurfaceCard>
      </div>
      <div v-if="!loading" class="note">仅显示最近 500 条，合计为全部条目</div>
    </van-pull-refresh>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { showToast } from 'vant'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import { getSettlements, type SettlementVo } from '@/api/settlement'
import { filterItems, formatMoney, itemTime, statusTag, statusText, type IncomeFilter } from '@/utils/income'

const tab = ref<IncomeFilter>('all')
const loading = ref(false)
const refreshing = ref(false)
const data = ref<SettlementVo>({ pendingTotal: '0', exportedTotal: '0', items: [] })

const rows = computed(() => filterItems(data.value.items, tab.value))

async function load() {
  try {
    const res: any = await getSettlements()
    const d = res.data as SettlementVo | undefined
    data.value = {
      pendingTotal: d?.pendingTotal ?? '0',
      exportedTotal: d?.exportedTotal ?? '0',
      items: d?.items ?? []
    }
  } catch {
    showToast('加载失败，请稍后重试')
  }
}

async function onRefresh() {
  try {
    await load()
  } finally {
    refreshing.value = false
  }
}

onMounted(async () => {
  loading.value = true
  try {
    await load()
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.income-page {
  padding: var(--space-3);
  min-height: 100%;
}
.summary {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-3);
  margin-bottom: var(--space-3);
}
.sum-label { font-size: var(--fs-small); color: var(--text-muted); }
.sum-value { margin-top: var(--space-2); font-size: var(--fs-h3); font-weight: 700; color: var(--text-primary); overflow-wrap: anywhere; }
.sum-value.pending { color: var(--color-primary); }
.tabs { margin-bottom: var(--space-3); }
.loading { padding: var(--space-8) 0; }
.list { display: flex; flex-direction: column; gap: var(--space-3); }
.head { display: flex; justify-content: space-between; align-items: center; gap: var(--space-3); }
.brand { font-size: var(--fs-small); color: var(--text-muted); }
.store { font-size: var(--fs-lead); font-weight: 600; color: var(--text-primary); margin: var(--space-2) 0; }
.meta { font-size: var(--fs-small); color: var(--text-secondary); }
.foot { display: flex; justify-content: space-between; align-items: center; gap: var(--space-3); margin-top: var(--space-2); }
.reason { margin-top: var(--space-1); overflow-wrap: anywhere; }
.note { margin-top: var(--space-4); text-align: center; font-size: var(--fs-caption); color: var(--text-muted); }
.time { font-size: var(--fs-small); color: var(--text-muted); }
.amount { font-size: var(--fs-lead); font-weight: 700; color: var(--color-primary); }
.kind { margin-right: var(--space-2); vertical-align: middle; }
@media (min-width: 768px) {
  .income-page { max-width: 720px; margin: 0 auto; padding: var(--space-5); }
}
</style>
