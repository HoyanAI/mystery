<template>
  <div class="detail-page">
    <van-button class="back-button" icon="arrow-left" round size="small" @click="router.replace('/tasks')">
      返回我的任务
    </van-button>
    <van-loading v-if="loading && !item" class="loading" vertical>加载中</van-loading>
    <van-empty v-else-if="!item" :description="loadError || '任务不存在或已撤回'">
      <van-button v-if="loadError" round size="small" @click="refresh">重试</van-button>
    </van-empty>

    <template v-else>
      <div v-if="item.visitorStatus === 'returned'" class="return-box">
        <div class="return-title">任务被退回，请补正后重新提交</div>
        <div class="return-text">{{ item.returnReason || '未填写原因' }}</div>
      </div>
      <div v-else-if="gatedExam" class="exam-box">
        <div class="return-title">先通过考试才能开始这个任务</div>
        <div class="return-text">本轮考试状态：{{ examStateText[gatedExam.state] }}</div>
        <van-button round block type="primary" class="exam-btn" @click="router.push(`/exams/${gatedExam.target}`)">去考试</van-button>
      </div>
      <div v-else-if="isReleased(item)" class="done-box">任务已放行，仅可查看任务摘要</div>
      <div v-else-if="item.visitorStatus === 'submitted'" class="done-box">问卷已提交，等待审核。需要补正时会在这里提示。</div>

      <SurfaceCard tier="lowest">
        <SectionHeader :title="item.storeName" :subtitle="isReleased(item) ? undefined : item.tenantName">
          <template #actions>
            <van-tag :type="visitorStatusTag(item.visitorStatus)" plain round>
              {{ taskStatusText(item) }}
            </van-tag>
          </template>
        </SectionHeader>
        <van-cell-group :border="false">
          <template v-if="!isReleased(item)">
            <van-cell title="门店编号" :value="item.storeCode || '—'" />
            <van-cell title="城市" :value="item.city || '—'" />
            <van-cell title="门店地址" :value="item.address || '—'" is-link @click="copyAddress" />
            <van-cell title="轮次" :value="item.roundName" />
          </template>
          <van-cell :title="isReleased(item) ? '金额' : '单价'" :value="`¥${item.finalPrice}`" />
          <van-cell title="执行时间" :value="`${item.startDate} 至 ${item.endDate}`" />
          <van-cell v-if="!isReleased(item)" title="提交次数" :value="String(item.submitCount ?? 0)" />
        </van-cell-group>
        <p v-if="!isReleased(item)" class="hint">点击门店地址可复制</p>
      </SurfaceCard>

      <div v-if="fillButtonText(item.visitorStatus) && !gatedExam" class="actions">
        <van-button round block type="primary" @click="goFill">{{ fillButtonText(item.visitorStatus) }}</van-button>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getTask, type TaskVo } from '@/api/task'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import SectionHeader from '@/components/common/SectionHeader.vue'
import { fillButtonText, isReleased, taskStatusText, visitorStatusTag } from '@/utils/task'
import { useTaskRefresh } from '@/composables/useTaskRefresh'
import { savePending } from '@/utils/answerQueue'
import { getExam, type ExamVo } from '@/api/exam'
import { examStateText } from '@/utils/exam'

const route = useRoute()
const router = useRouter()
const taskId = String(route.params.id)
const item = ref<TaskVo | null>(null)
const loading = ref(false)
const loadError = ref('')
const exam = ref<ExamVo | null>(null)
/** 任务被考试拦住（gated）且本轮考试还没通过时，提示去考试 */
const gatedExam = computed(() => {
  if (item.value?.status !== 'gated') return undefined
  const e = exam.value
  return e && e.state !== 'passed' ? e : undefined
})

async function refresh() {
  if (loading.value) return
  loading.value = true
  loadError.value = ''
  try {
    const res = await getTask(taskId)
    item.value = (res.data as TaskVo) || null
    if (item.value?.visitorStatus === 'submitted') savePending(taskId, { items: [], currentModule: null })
    // 按任务所属轮次查询；考试不存在不影响任务详情
    exam.value = null
    if (item.value?.status === 'gated' && item.value.roundId) {
      await getExam(item.value.roundId, true)
        .then(r => { exam.value = r.data as ExamVo || null })
        .catch(() => {})
    }
  } catch (error: any) {
    item.value = null
    loadError.value = error?.message || '任务加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

onMounted(refresh)
useTaskRefresh(refresh, () => item.value?.visitorStatus === 'submitted' && !isReleased(item.value))

function goFill() {
  if (!item.value || !fillButtonText(item.value.visitorStatus)) return
  router.push(`/tasks/${taskId}/fill`)
}

async function copyAddress() {
  const text = item.value?.address
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    showToast('地址已复制')
  } catch {
    // 微信等环境可能不允许剪贴板接口，退回到选中复制
    const ta = document.createElement('textarea')
    ta.value = text
    document.body.appendChild(ta)
    ta.select()
    try {
      document.execCommand('copy')
      showToast('地址已复制')
    } catch {
      showToast('复制失败，请长按地址手动复制')
    } finally {
      document.body.removeChild(ta)
    }
  }
}
</script>

<style scoped>
.detail-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-3);
}
.back-button { align-self: flex-start; }
.loading { padding: var(--space-8) 0; }
.return-box {
  background: var(--color-danger-soft);
  border-radius: var(--radius-lg);
  padding: var(--space-4);
  color: var(--color-danger);
}
.return-title { font-weight: 700; font-size: var(--fs-body); }
.return-text { margin-top: var(--space-2); font-size: var(--fs-small); white-space: pre-wrap; word-break: break-all; }
.exam-box {
  background: var(--color-warning-soft);
  border-radius: var(--radius-lg);
  padding: var(--space-4);
  color: var(--color-warning);
}
.exam-btn { margin-top: var(--space-3); }
.done-box {
  background: var(--color-success-soft);
  color: var(--color-success);
  border-radius: var(--radius-lg);
  padding: var(--space-3) var(--space-4);
  font-size: var(--fs-small);
  font-weight: 600;
}
.hint { margin: var(--space-2) 0 0; font-size: var(--fs-caption); color: var(--text-muted); }
.actions { padding: var(--space-2) 0; }
@media (min-width: 768px) {
  .detail-page { max-width: 720px; margin: 0 auto; padding: var(--space-5); }
}
</style>
