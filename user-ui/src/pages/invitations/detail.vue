<template>
  <div class="detail-page">
    <van-button class="back-button" icon="arrow-left" round size="small" @click="router.replace('/invitations')">
      返回我的邀请
    </van-button>
    <van-loading v-if="loading && !item" class="loading" vertical>加载中</van-loading>
    <van-empty v-else-if="!item" description="邀请不存在或已被撤销" />

    <template v-else>
      <SurfaceCard tier="lowest">
        <SectionHeader :title="item.storeName" :subtitle="item.tenantName">
          <template #actions>
            <van-tag :type="invitationStatusTag(item.status)" plain round>
              {{ invitationStatusText(item.status) }}
            </van-tag>
          </template>
        </SectionHeader>
        <div v-if="item.status === 'sent'" class="countdown" :class="{ urgent: isUrgent(item.expireTime, now) }">
          {{ countdownText(item.expireTime, now) }}
        </div>
        <van-cell-group :border="false">
          <van-cell title="品牌" :value="item.tenantName" />
          <van-cell title="城市" :value="item.city || '—'" />
          <van-cell title="门店地址" :value="item.storeAddress || '—'" is-link @click="copyAddress" />
          <van-cell title="单价" :value="`¥${item.finalPrice}`" />
          <van-cell title="轮次" :value="item.roundName" />
          <van-cell title="执行时间" :value="`${item.startDate} 至 ${item.endDate}`" />
          <van-cell title="邀请时间" :value="item.sentTime || '—'" />
          <van-cell title="回复截止" :value="item.expireTime || '—'" />
          <van-cell v-if="item.respondTime" title="回复时间" :value="item.respondTime" />
        </van-cell-group>
        <p class="hint">点击门店地址可复制</p>
      </SurfaceCard>

      <SurfaceCard v-if="exam && examVisible" tier="lowest" clickable @click="router.push(`/exams/${exam.target}`)">
        <SectionHeader title="访问员考试" :subtitle="exam.paperName">
          <template #actions>
            <van-tag :type="examStateTag(exam.state)" plain round>{{ examStateText[exam.state] }}</van-tag>
          </template>
        </SectionHeader>
        <van-button round block :type="exam.state === 'passed' ? 'default' : 'primary'">{{ examButton }}</van-button>
      </SurfaceCard>

      <div v-if="actionable" class="actions">
        <van-button round block type="primary" :loading="acting" :disabled="acting" @click="onAccept">接受</van-button>
        <van-button round block plain :disabled="acting" @click="onReject">拒绝</van-button>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showDialog, showToast } from 'vant'
import { acceptInvitation, rejectInvitation } from '@/api/invitation'
import { getExam, type ExamVo } from '@/api/exam'
import { examStateTag, examStateText } from '@/utils/exam'
import { useInvitationStore } from '@/stores/invitation'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import SectionHeader from '@/components/common/SectionHeader.vue'
import {
  canRespond,
  countdownText,
  invitationStatusTag,
  invitationStatusText,
  isUrgent
} from '@/utils/invitation'

const route = useRoute()
const router = useRouter()
const store = useInvitationStore()
const loading = ref(false)
const acting = ref(false)
const now = ref(Date.now())
let timer: ReturnType<typeof setInterval> | undefined

const item = computed(() => store.list.find(i => String(i.invitationId) === String(route.params.id)))
const exam = ref<ExamVo | null>(null)
// 已接受或已选中才显示考试入口
const examVisible = computed(() => item.value?.status === 'accepted' || item.value?.status === 'selected')
const examButton = computed(() => (exam.value && ['todo', 'doing', 'failed', 'reusable'].includes(exam.value.state) ? '去考试' : '查看考试'))
const actionable = computed(() => !!item.value && canRespond(item.value, now.value))

async function load() {
  loading.value = true
  try {
    await store.refresh()
    await loadExam(examVisible.value ? item.value?.roundId : undefined)
  } finally {
    loading.value = false
  }
}

/** 直接按邀请所属轮次获取考试，考试不存在不影响邀请详情 */
async function loadExam(roundId?: string | number) {
  exam.value = null
  if (roundId === undefined || roundId === null || roundId === '') return
  try {
    const res = await getExam(roundId, true)
    exam.value = res.data as ExamVo || null
  } catch {
    // 忽略
  }
}

async function copyAddress() {
  const text = item.value?.storeAddress
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
  } catch {
    // 微信等环境可能没有剪贴板接口，退回到 execCommand
    const el = document.createElement('textarea')
    el.value = text
    document.body.appendChild(el)
    el.select()
    const ok = document.execCommand('copy')
    document.body.removeChild(el)
    if (!ok) {
      showToast('复制失败，请长按地址手动复制')
      return
    }
  }
  showToast('地址已复制')
}

async function onAccept() {
  if (!item.value || acting.value) return
  acting.value = true
  try {
    await acceptInvitation(item.value.invitationId)
    await loadExam(item.value?.roundId)
    if (exam.value && exam.value.state !== 'passed') {
      const examId = exam.value.target
      const go = await showConfirmDialog({
        title: '已接受',
        message: '已接受，等待前台确认承接人。本轮有考试，现在就可以考，不必等前台确认。',
        confirmButtonText: '去考试',
        cancelButtonText: '稍后再说'
      }).then(() => true, () => false)
      if (go) {
        router.push(`/exams/${examId}`)
        return
      }
    } else {
      await showDialog({ title: '已接受', message: '已接受，等待前台确认承接人' })
    }
  } catch {
    // 错误提示由请求封装统一弹出
  } finally {
    await load().catch(() => {})
    acting.value = false
  }
}

async function onReject() {
  if (!item.value || acting.value) return
  try {
    await showConfirmDialog({ title: '拒绝邀请', message: '拒绝后不能再接受这条邀请，确定拒绝？' })
  } catch {
    return
  }
  acting.value = true
  try {
    await rejectInvitation(item.value.invitationId)
    showToast('已拒绝')
  } catch {
    // 同上
  } finally {
    await load().catch(() => {})
    acting.value = false
  }
}

onMounted(() => {
  timer = setInterval(() => { now.value = Date.now() }, 30000)
  load()
})
onBeforeUnmount(() => clearInterval(timer))
</script>

<style scoped>
.detail-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-3);
  padding-bottom: calc(var(--space-6) + env(safe-area-inset-bottom));
}
.back-button { align-self: flex-start; }
.loading { padding: var(--space-8) 0; }
.countdown { font-size: var(--fs-small); color: var(--text-muted); margin-bottom: var(--space-2); }
.countdown.urgent { color: var(--color-danger); font-weight: 600; }
.hint { margin: var(--space-2) 0 0; font-size: var(--fs-caption); color: var(--text-muted); }
.actions { display: flex; flex-direction: column; gap: var(--space-3); }
@media (min-width: 768px) {
  .detail-page { max-width: 720px; margin: 0 auto; padding: var(--space-5); }
}
</style>
