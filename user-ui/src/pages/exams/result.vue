<template>
  <div class="result-page">
    <van-loading v-if="loading && !result" class="loading" vertical>加载中</van-loading>
    <van-empty v-else-if="!result" :description="loadError || '没有找到考试结果'">
      <van-button round size="small" type="primary" @click="load">重试</van-button>
    </van-empty>

    <template v-else>
      <SurfaceCard tier="lowest" class="summary" :class="result.passed ? 'ok' : 'bad'">
        <div class="verdict">{{ result.passed ? '恭喜，考试通过' : '这次没有通过' }}</div>
        <div class="score">{{ result.score }}<span class="full"> / {{ result.totalScore }} 分</span></div>
        <div class="meta">及格要求：{{ passRequirementText(result.passRate) }}　第 {{ result.attemptNo }} 次考试</div>
      </SurfaceCard>

      <SurfaceCard v-if="!result.passed" tier="lowest">
        <SectionHeader :title="result.wrong.length ? `答错或漏答的题（${result.wrong.length}）` : '本次没有错题记录'" subtitle="复习培训材料后再考，效果更好" />
        <ul class="wrong">
          <li v-for="w in result.wrong" :key="w.no">
            <span class="w-no">第 {{ w.no }} 题</span>
            <span class="w-title">{{ w.title }}</span>
          </li>
        </ul>
      </SurfaceCard>

      <SurfaceCard v-else-if="result.review?.length" tier="lowest">
        <SectionHeader title="逐题回顾" />
        <div v-for="r in result.review" :key="r.no" class="review">
          <div class="r-head">
            <span class="w-no">第 {{ r.no }} 题</span>
            <van-tag plain round :type="r.kind === 'multi' ? 'warning' : 'primary'">{{ questionKindText(r.kind) }}</van-tag>
            <van-tag v-if="sameSet(r.answer, r.chosen)" plain round type="success">答对</van-tag>
            <van-tag v-else plain round type="danger">答错</van-tag>
          </div>
          <p class="r-title">{{ r.title }}</p>
          <ul class="r-options">
            <li
              v-for="o in r.options"
              :key="o.value"
              :class="{ right: r.answer.includes(o.value), mine: r.chosen.includes(o.value) }"
            >
              <span class="r-label">{{ o.label }}</span>
              <span v-if="r.answer.includes(o.value)" class="r-mark right">正确答案</span>
              <span v-if="r.chosen.includes(o.value)" class="r-mark" :class="{ right: r.answer.includes(o.value) }">我的选择</span>
            </li>
          </ul>
          <p v-if="!r.chosen.length" class="r-none">这题没有作答</p>
          <p v-if="r.analysis" class="r-analysis">解析：{{ r.analysis }}</p>
        </div>
      </SurfaceCard>

      <div class="actions">
        <p v-if="hint" class="hint">{{ hint }}</p>
        <template v-if="result.passed">
          <van-button v-if="goVerify" round block type="primary" @click="toVerify">去实名认证</van-button>
          <template v-else-if="result.target !== 'global'">
            <van-button round block type="primary" @click="router.replace('/tasks')">查看我的任务</van-button>
            <van-button round block plain @click="router.replace('/')">返回首页</van-button>
          </template>
          <van-button v-else round block type="primary" @click="router.replace('/')">返回首页</van-button>
        </template>
        <template v-else>
          <van-button v-if="retryText" round block type="primary" @click="router.replace(`/exams/${result.target}`)">{{ retryText }}</van-button>
          <van-button round block plain @click="router.replace('/')">返回首页</van-button>
        </template>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import SectionHeader from '@/components/common/SectionHeader.vue'
import { getAttemptResult, getExam, type ExamResultVo, type ExamVo } from '@/api/exam'
import { useAuthStore } from '@/stores/auth'
import { needVerifyAfterExam, passRequirementText, questionKindText } from '@/utils/exam'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const attemptId = String(route.params.attemptId)

const result = ref<ExamResultVo | null>(null)
/** 考试概况，用来判断还能不能再考；取不到不影响结果展示 */
const exam = ref<ExamVo | null>(null)
const loading = ref(false)
const loadError = ref('')
const sessionVersion = authStore.sessionVersion
let active = true

function isCurrent() {
  return active && authStore.sessionVersion === sessionVersion
}

const goVerify = computed(
  () => !!result.value?.passed && result.value.target === 'global' && needVerifyAfterExam(authStore.userInfo?.authStatus)
)
const retryText = computed(() => {
  const s = exam.value?.state
  if (s === 'failed') return '再考一次'
  if (s === 'doing') return '继续考试'
  // 概况取不到时给个入口，进去后由考试页判断
  return exam.value ? '' : '去考试页'
})
const hint = computed(() => {
  if (result.value?.passed) return goVerify.value ? '通识考试已通过，现在可以提交实名认证了' : ''
  return exam.value?.state === 'exhausted' ? '考试次数已用完，请联系工作人员' : ''
})

function sameSet(a: string[], b: string[]) {
  return a.length === b.length && a.every(x => b.includes(x))
}

async function load() {
  if (!isCurrent() || loading.value) return
  loading.value = true
  loadError.value = ''
  try {
    const res = await getAttemptResult(attemptId)
    if (!isCurrent()) return
    result.value = (res.data as ExamResultVo) || null
  } catch (e: any) {
    if (!isCurrent()) return
    result.value = null
    loadError.value = e?.message || '结果加载失败，请稍后重试'
    loading.value = false
    return
  }
  try {
    if (result.value) {
      const res = await getExam(result.value.target, true)
      if (!isCurrent() || !result.value) return
      exam.value = (res.data as ExamVo) || null
      // 通识通过后实名要求会变
      if (result.value.passed && result.value.target === 'global') await authStore.fetchUserInfo().catch(() => {})
    }
  } catch {
    if (isCurrent()) exam.value = null
  } finally {
    loading.value = false
  }
}

async function toVerify() {
  await authStore.fetchUserInfo().catch(() => {})
  if (isCurrent()) router.replace('/verify')
}

onMounted(load)
watch(() => authStore.sessionVersion, () => {
  result.value = null
  exam.value = null
  loading.value = false
}, { flush: 'sync' })
onBeforeUnmount(() => { active = false })
</script>

<style scoped>
.result-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-3);
  padding-bottom: calc(var(--space-6) + env(safe-area-inset-bottom));
}
.loading { padding: var(--space-8) 0; }
.summary { text-align: center; }
.summary.ok .verdict { color: var(--color-success); }
.summary.bad .verdict { color: var(--color-danger); }
.verdict { font-size: var(--fs-lead); font-weight: 700; }
.score { margin: var(--space-2) 0; font-size: var(--fs-display); font-weight: 700; color: var(--text-primary); }
.full { font-size: var(--fs-body); font-weight: 400; color: var(--text-muted); }
.meta { font-size: var(--fs-small); color: var(--text-secondary); }
.wrong { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--space-3); }
.wrong li { display: flex; gap: var(--space-3); font-size: var(--fs-small); }
.w-no { flex-shrink: 0; font-weight: 600; color: var(--color-danger); }
.review .w-no { color: var(--text-primary); }
.w-title { min-width: 0; white-space: pre-wrap; overflow-wrap: anywhere; color: var(--text-primary); }
.review { padding: var(--space-4) 0; border-top: 1px solid var(--border-color); }
.review:first-of-type { border-top: 0; }
.r-head { display: flex; align-items: center; gap: var(--space-2); }
.r-title { margin: var(--space-2) 0; font-weight: 600; white-space: pre-wrap; overflow-wrap: anywhere; }
.r-options { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--space-2); }
.r-options li {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  font-size: var(--fs-small);
}
.r-options li.right { border-color: var(--color-success); background: var(--color-success-soft); }
.r-options li.mine:not(.right) { border-color: var(--color-danger); background: var(--color-danger-soft); }
.r-label { flex: 1; min-width: 0; overflow-wrap: anywhere; }
.r-mark { flex-shrink: 0; font-size: var(--fs-caption); color: var(--color-danger); }
.r-mark.right { color: var(--color-success); }
.r-none { margin: var(--space-2) 0 0; font-size: var(--fs-caption); color: var(--color-danger); }
.r-analysis { margin: var(--space-2) 0 0; font-size: var(--fs-small); color: var(--text-secondary); white-space: pre-wrap; overflow-wrap: anywhere; }
.actions { display: flex; flex-direction: column; gap: var(--space-3); }
.hint { margin: 0; text-align: center; font-size: var(--fs-small); color: var(--text-secondary); }
@media (min-width: 768px) {
  .result-page { max-width: 720px; margin: 0 auto; padding: var(--space-5); }
}
</style>
