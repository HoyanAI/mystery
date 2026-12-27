<template>
  <div class="paper-page">
    <van-loading v-if="loading && !paper" class="loading" vertical>加载中</van-loading>
    <van-empty v-else-if="!paper" :description="loadError || '试卷加载失败'">
      <van-button round size="small" type="primary" @click="load">重试</van-button>
      <van-button round size="small" class="gap" @click="router.replace('/')">返回首页</van-button>
    </van-empty>

    <template v-else-if="question">
      <div class="top">
        <div class="top-row">
          <span class="name">{{ paper.paperName }}</span>
          <span class="count">已答 {{ done }}/{{ total }}</span>
        </div>
        <van-progress :percentage="percent" :show-pivot="false" stroke-width="6" />
      </div>

      <SurfaceCard tier="lowest" class="question">
        <div class="q-head">
          <span class="q-no">第 {{ index + 1 }} 题 / 共 {{ total }} 题</span>
          <van-tag :type="question.kind === 'multi' ? 'warning' : 'primary'" plain round>{{ questionKindText(question.kind) }}</van-tag>
        </div>
        <p class="q-title">{{ question.title }}</p>

        <van-checkbox-group
          v-if="question.kind === 'multi'"
          :model-value="answers[question.key] || []"
          class="options"
          @update:model-value="(v: string[]) => setAnswer(question!.key, question!, v)"
        >
          <van-checkbox
            v-for="o in question.options"
            :key="o.value"
            :name="o.value"
            shape="square"
            class="option"
            :class="{ on: (answers[question.key] || []).includes(o.value) }"
          >
            {{ o.label }}
          </van-checkbox>
        </van-checkbox-group>
        <van-radio-group
          v-else
          :model-value="(answers[question.key] || [])[0]"
          class="options"
          @update:model-value="(v: string) => setAnswer(question!.key, question!, [v])"
        >
          <van-radio
            v-for="o in question.options"
            :key="o.value"
            :name="o.value"
            class="option"
            :class="{ on: (answers[question.key] || [])[0] === o.value }"
          >
            {{ o.label }}
          </van-radio>
        </van-radio-group>
        <p v-if="question.kind === 'multi'" class="multi-tip">多选题，选出所有正确的选项</p>
      </SurfaceCard>

      <div class="bar">
        <van-button round plain size="small" :disabled="index === 0 || submitting" @click="go(index - 1)">上一题</van-button>
        <van-button round plain size="small" :disabled="submitting" @click="sheetShow = true">答题卡</van-button>
        <van-button v-if="index < total - 1" round type="primary" size="small" :disabled="submitting" @click="go(index + 1)">下一题</van-button>
        <van-button v-else round type="primary" size="small" :loading="submitting" :disabled="submitting" @click="onSubmit">交卷</van-button>
      </div>

      <van-popup v-model:show="sheetShow" position="bottom" round class="sheet">
        <div class="sheet-body">
          <div class="sheet-head">
            <span>答题卡</span>
            <span class="sheet-sub">已答 {{ done }}/{{ total }}</span>
          </div>
          <div class="grid">
            <button
              v-for="(q, i) in paper.questions"
              :key="q.key"
              type="button"
              class="cell"
              :class="{ answered: isAnswered(answers, q.key), current: i === index }"
              @click="jump(i)"
            >
              {{ i + 1 }}
            </button>
          </div>
          <div class="sheet-actions">
            <van-button round plain block :disabled="done === total" @click="jumpUnanswered">跳到下一道未答的题</van-button>
            <van-button round type="primary" block :loading="submitting" :disabled="submitting" @click="onSubmit">交卷</van-button>
          </div>
        </div>
      </van-popup>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showToast } from 'vant'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import { getAttempt, getAttemptResult, submitAttempt, type ExamAttemptVo, type ExamQuestion } from '@/api/exam'
import {
  answeredCount, clearLocalAttempt, isAnswered, loadLocalAnswers, loadLocalPaper, nextUnanswered,
  questionKindText, saveLocalAnswers, saveLocalPaper, submitConfirmText, type ExamAnswers
} from '@/utils/exam'

const route = useRoute()
const router = useRouter()
const attemptId = String(route.params.attemptId)

const paper = ref<ExamAttemptVo | null>(null)
const answers = ref<ExamAnswers>({})
const index = ref(0)
const loading = ref(false)
const loadError = ref('')
const submitting = ref(false)
const sheetShow = ref(false)

const total = computed(() => paper.value?.questions.length || 0)
const question = computed(() => paper.value?.questions[index.value])
const done = computed(() => (paper.value ? answeredCount(paper.value.questions, answers.value) : 0))
const percent = computed(() => (total.value ? Math.round((done.value / total.value) * 100) : 0))

function setPaper(p: ExamAttemptVo) {
  paper.value = p
  // 恢复本机上次的作答，并停在第一道没答的题
  answers.value = loadLocalAnswers(attemptId, p.questions)
  index.value = Math.max(0, nextUnanswered(p.questions, answers.value, 0))
}

async function load() {
  if (loading.value) return
  loading.value = true
  loadError.value = ''
  try {
    const p = (await getAttempt(attemptId)).data as ExamAttemptVo
    saveLocalPaper(attemptId, p)
    setPaper(p)
  } catch (e: any) {
    // 没有响应说明是断网：用本机保存的题目继续答
    const cached = isNetworkError(e) ? loadLocalPaper<ExamAttemptVo>(attemptId) : null
    if (cached?.questions?.length) {
      setPaper(cached)
      showToast('网络不通，已用本机保存的题目继续')
    } else if (await alreadySubmitted()) {
      router.replace(`/exams/attempts/${attemptId}/result`)
    } else {
      loadError.value = e?.message || '试卷加载失败，请检查网络后重试'
    }
  } finally {
    loading.value = false
  }
}

/** 请求没拿到任何响应（断网、超时），不是服务端业务错误 */
function isNetworkError(e: any) {
  return typeof e?.code !== 'number' && !e?.response
}

/** 已交卷的卷子取不到题目，但能取到结果 */
async function alreadySubmitted() {
  try {
    await getAttemptResult(attemptId)
    return true
  } catch {
    return false
  }
}

function setAnswer(key: string, q: ExamQuestion, value: string[]) {
  const next = { ...answers.value }
  const picked = q.kind === 'multi' ? value : value.slice(0, 1)
  if (picked.length) next[key] = picked
  else delete next[key]
  answers.value = next
  // 每次选择都存到本机，刷新或断网重进能恢复
  saveLocalAnswers(attemptId, next)
}

function go(i: number) {
  if (i >= 0 && i < total.value) index.value = i
}

function jump(i: number) {
  go(i)
  sheetShow.value = false
}

function jumpUnanswered() {
  if (!paper.value) return
  const i = nextUnanswered(paper.value.questions, answers.value, index.value + 1)
  if (i >= 0) jump(i)
}

async function onSubmit() {
  if (!paper.value || submitting.value) return
  const text = submitConfirmText(total.value - done.value)
  if (text) {
    try {
      await showConfirmDialog({ title: '还有题没答', message: text, confirmButtonText: '交卷', cancelButtonText: '继续答题' })
    } catch {
      return
    }
  }
  submitting.value = true
  try {
    await submitAttempt(attemptId, answers.value)
    clearLocalAttempt(attemptId)
    sheetShow.value = false
    router.replace(`/exams/attempts/${attemptId}/result`)
  } catch (e: any) {
    // 作答仍保留在本机，可以直接再点交卷（重复交卷返回第一次的结果）
    showToast(typeof e?.code === 'number' && e?.message ? e.message : '交卷没成功，作答已保留，请检查网络后重试')
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.paper-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-3);
  padding-bottom: calc(80px + env(safe-area-inset-bottom));
}
.loading { padding: var(--space-8) 0; }
.gap { margin-left: var(--space-2); }
.top { display: flex; flex-direction: column; gap: var(--space-2); }
.top-row { display: flex; justify-content: space-between; gap: var(--space-3); font-size: var(--fs-small); }
.name { flex: 1; min-width: 0; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.count { color: var(--text-secondary); }
.q-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: var(--space-3); }
.q-no { font-size: var(--fs-small); color: var(--text-muted); }
.q-title { margin: 0 0 var(--space-4); font-size: var(--fs-body); line-height: var(--lh-normal); font-weight: 600; white-space: pre-wrap; overflow-wrap: anywhere; }
.options { display: flex; flex-direction: column; gap: var(--space-3); }
.option {
  padding: var(--space-3);
  min-height: var(--touch-min);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  overflow-wrap: anywhere;
}
.option.on { border-color: var(--color-primary); background: var(--color-primary-soft); }
.multi-tip { margin: var(--space-3) 0 0; font-size: var(--fs-caption); color: var(--text-muted); }
.bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  display: flex;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-3);
  padding-bottom: calc(var(--space-3) + env(safe-area-inset-bottom));
  background: var(--surface-container-lowest);
  box-shadow: var(--elev-3);
}
.bar .van-button { flex: 1; height: var(--touch-min); }
.sheet-body { padding: var(--space-4); padding-bottom: calc(var(--space-4) + env(safe-area-inset-bottom)); }
.sheet-head { display: flex; justify-content: space-between; font-weight: 700; margin-bottom: var(--space-3); }
.sheet-sub { font-weight: 400; font-size: var(--fs-small); color: var(--text-secondary); }
.grid { display: grid; grid-template-columns: repeat(6, 1fr); gap: var(--space-2); max-height: 40vh; overflow-y: auto; margin-bottom: var(--space-4); }
.cell {
  min-height: var(--touch-min);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  background: var(--surface-container-low);
  color: var(--text-secondary);
  font-size: var(--fs-small);
}
.cell.answered { background: var(--color-primary-soft); border-color: var(--color-primary); color: var(--color-primary); }
.cell.current { outline: 2px solid var(--color-primary); }
.sheet-actions { display: flex; flex-direction: column; gap: var(--space-3); }
@media (min-width: 768px) {
  .paper-page { max-width: 720px; margin: 0 auto; padding: var(--space-5); }
  /* 桌面宽度有侧边栏，跟随内容区而不是整个窗口 */
  .bar { position: sticky; }
  .grid { grid-template-columns: repeat(10, 1fr); }
}
</style>
