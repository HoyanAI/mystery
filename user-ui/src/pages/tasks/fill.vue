<template>
  <div class="fill-page">
    <van-loading v-if="loading" class="loading" vertical>正在读取答题进度</van-loading>
    <van-empty v-else-if="loadError" :description="loadError">
      <van-button round plain size="small" @click="leave">返回任务</van-button>
      <van-button round type="primary" size="small" @click="loadStep">重新读取</van-button>
    </van-empty>
    <van-empty v-else-if="q?.readonly" image="search" description="问卷已提交，等待审核">
      <van-button round plain @click="leave">返回任务</van-button>
    </van-empty>
    <template v-else-if="q">
      <header class="head">
        <div class="head-top">
          <div v-if="question" class="module-title">
            {{ q.modules[0]?.title }}
            <van-tag :type="question.required ? 'primary' : 'default'">{{ question.required ? '必答' : '选答' }}</van-tag>
          </div>
          <span v-else>{{ returnReason ? '补正进度' : '答题进度' }}</span>
          <span v-if="question" class="sync" :class="{ warn: !online || saveError }" aria-live="polite">
            {{ syncText }}
            <button v-if="pending.length && saveError && online" class="retry" @click="flush()">重试</button>
          </span>
        </div>
        <template v-if="progress">
          <div class="counts">
            <span>{{ returnReason ? '补正共' : '共' }} <strong>{{ progress.total }}</strong> 题</span>
            <span class="answered">已答 <strong>{{ progress.done }}</strong> 题</span>
            <span>未答 <strong>{{ progress.remaining }}</strong> 题</span>
          </div>
          <van-progress
            :percentage="progress.percentage" :show-pivot="false"
            stroke-width="var(--space-2)" track-color="var(--surface-container)" color="var(--color-primary)"
            role="progressbar" :aria-label="returnReason ? '补正进度' : '答题进度'"
            :aria-valuenow="progress.done" :aria-valuemax="progress.total"
          />
        </template>
        <span v-else>已确认 {{ q.completedCount }} 题</span>
        <div v-if="returnReason" class="return-box">退回原因：{{ returnReason }}</div>
      </header>

      <main v-if="q.finished" class="body finish">
        <van-icon name="passed" size="48" color="var(--color-success)" />
        <h2>{{ returnReason ? '补正完成' : '已完成所有题目' }}</h2>
        <p>问卷尚未提交。确认交卷后，审核人员会收到答卷。</p>
      </main>
      <main v-else-if="question" class="body" :inert="busy">
        <div v-if="!q.completedCount" class="notice">
          {{ returnReason ? '请按顺序补正，未退回的题目无需重新填写。' : '问卷每次显示一道题，请核对答案后再继续。' }}
          退出后可从当前题继续。
        </div>
        <form-create-mobile
          :key="question.questionKey"
          v-model:api="fApi"
          :rule="rules"
          :option="formOption"
          @change="onChange"
        />
        <van-button v-if="!question.required && question.kind === 'single' && answered" plain size="small" @click="clearChoice">
          清除选择
        </van-button>
        <p v-if="saveError" class="error" role="alert">{{ saveError }}</p>
      </main>

      <footer class="foot">
        <div v-if="question" class="lock-note">进入下一题后将无法修改本题</div>
        <van-button round plain :disabled="busy" @click="leave">返回任务</van-button>
        <van-button v-if="q.finished" round type="primary" :loading="busy" @click="onSubmit">确认交卷</van-button>
        <van-button v-else-if="question" round type="primary" :loading="busy" @click="onAdvance">
          {{ !question.required && !answered ? '跳过本题' : '下一题' }}
        </van-button>
      </footer>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import {
  advanceQuestion, getQuestionnaire, getSheet, getTask, saveAnswers, submitTask,
  type QuestionMeta, type QuestionnaireVo, type SheetVo
} from '@/api/task'
import { useFillStore } from '@/stores/fill'
import { useTaskStore } from '@/stores/task'
import { useTaskRefresh } from '@/composables/useTaskRefresh'
import { prepareDictationUpload } from '@/utils/dictation'
import { moduleRules, type PageRule } from '@/utils/renderRules'
import { advanceBlocker, answerProgress, currentQuestion, hasAnswer, pendingForStep } from '@/utils/answerStep'
import {
  applySaveResult, classifyError, createAnswerFlusher, loadPending, savePending, type AnswerItem
} from '@/utils/answerQueue'

const route = useRoute()
const router = useRouter()
const fillStore = useFillStore()
const taskStore = useTaskStore()
const taskId = String(route.params.id)
const loading = ref(true)
const loadError = ref('')
const busy = ref(false)
const q = shallowRef<QuestionnaireVo>()
const progress = computed(() => q.value && answerProgress(q.value))
const question = computed(() => q.value && currentQuestion(q.value))
const returnReason = ref('')
const fApi = ref<any>(null)
const rules = ref<PageRule[]>([])
const formOption = { submitBtn: false, resetBtn: false }
const draft = ref<AnswerItem>()
const pending = ref<AnswerItem[]>([])
const online = ref(navigator.onLine)
const saveError = ref('')
let timer: ReturnType<typeof setTimeout> | undefined
let disposed = false

const answered = computed(() => {
  const meta = question.value
  return meta?.attachment ? fillStore.list(meta.questionKey).length > 0 : hasAnswer(draft.value?.value)
})
const syncText = computed(() => {
  if (!online.value) return pending.value.length ? '已离线，待同步' : '已离线'
  if (saveError.value) return '保存失败'
  if (pending.value.length) return '保存中…'
  return answered.value ? '已保存' : '未作答'
})

function buildRules(schema: any[], meta: QuestionMeta): PageRule[] {
  const key = meta.questionKey
  const rule = moduleRules(schema, meta.moduleKey).find(r => r.field === key)
  if (!rule) throw new Error('当前题目无法显示，请重新读取')
  if (meta.attachment) {
    rule.type = 'gsAttachment'
    rule.props = { questionKey: key, setting: meta.attachment }
    delete rule.value
  } else if (draft.value) {
    rule.value = draft.value.value
  }
  if (!meta.transcribe || (meta.kind !== 'text' && meta.kind !== 'textarea')) return [rule]
  return [rule, {
    type: 'gsDictation',
    name: 'dict_' + key,
    props: {
      taskId,
      versionId: q.value?.versionId,
      questionKey: key,
      getValue: () => draft.value?.value,
      beforeUpload: () => prepareDictationUpload(flush, () => ({
        unsynced: pending.value.length > 0 || !!saveError.value,
        writable: !busy.value && question.value?.questionKey === key
      })),
      onFill: (text: string) => {
        if (busy.value || question.value?.questionKey !== key) return
        fApi.value?.setValue(key, text)
        recordAnswer(key, text)
      }
    }
  }]
}

function onChange(field: string, value: unknown, _rule: unknown, _api: unknown, setFlag: boolean) {
  if (!setFlag) recordAnswer(field, value)
}

function clearChoice() {
  const key = question.value?.questionKey
  if (busy.value || !key) return
  fApi.value?.setValue(key, null)
  recordAnswer(key, null)
}

function recordAnswer(key: string, value: unknown) {
  if (busy.value || disposed || key !== question.value?.questionKey || question.value.attachment) return
  const clientTime = Math.max(Date.now(), (draft.value?.clientTime ?? 0) + 1)
  draft.value = { questionKey: key, value: value === undefined ? null : value, clientTime }
  saveError.value = ''
  pending.value = [draft.value]
  persist()
  clearTimeout(timer)
  timer = setTimeout(flush, 500)
}

function persist() {
  savePending(taskId, { versionId: q.value?.versionId, items: pending.value, currentModule: null })
}

// 自动保存和“下一题”等待同一次同步。收到过期写入的回填时，让用户核对后再确认。
const flush = createAnswerFlusher(async () => {
  const meta = question.value
  if (!meta || !pending.value.length || !navigator.onLine) return false
  const items = pending.value
  try {
    const res = await saveAnswers(taskId, { versionId: q.value?.versionId, items, currentModule: meta.moduleKey })
    if (disposed || meta !== question.value) return false
    const result = applySaveResult(pending.value, items, res.data)
    const edited = pending.value !== items
    pending.value = result.queue
    persist()
    if (edited) return true
    const skipped = result.skipped[0]
    if (skipped) {
      draft.value = { questionKey: meta.questionKey, value: skipped.serverValue, clientTime: Number(skipped.serverClientTime) }
      fApi.value?.setValue(meta.questionKey, skipped.serverValue)
      showToast('答案已更新，请核对后再继续')
    }
    saveError.value = result.rejected[0]?.message || (pending.value.length ? '未能保存本题，请重试' : '')
  } catch (error: any) {
    if (disposed || meta !== question.value) return false
    saveError.value = classifyError(error) === 'network' ? '网络异常，恢复后请重试保存' : error?.message || '保存失败'
  }
  return false
})

async function onAdvance() {
  const meta = question.value
  if (busy.value || !meta || !q.value) return
  const incomplete = fillStore.isUploading() || fillStore.partialList(meta.questionKey).length > 0
  const blocker = advanceBlocker(meta, answered.value, incomplete, navigator.onLine)
  if (blocker) return showToast(blocker)
  busy.value = true
  try {
    clearTimeout(timer)
    const answer = draft.value
    await flush()
    if (disposed || saveError.value || pending.value.length || draft.value !== answer || question.value !== meta) return
    await advanceQuestion(taskId, q.value.versionId, meta.questionKey)
    if (!disposed) await loadStep()
  } catch (error: any) {
    if (disposed) return
    if (classifyError(error) === 'network') {
      // 请求可能已经生效。只读回进度，不自动再次确认。
      await loadStep()
    } else {
      showToast(error?.message || '未能确认本题，请重试')
    }
  } finally {
    busy.value = false
  }
}

async function onSubmit() {
  if (busy.value || !q.value?.finished || q.value.readonly) return
  if (!navigator.onLine) return showToast('请联网后再交卷')
  busy.value = true
  try {
    await submitTask(taskId, q.value.versionId)
    if (disposed) return
    showToast('提交成功')
    taskStore.refresh().catch(() => {})
    leave()
  } catch (error: any) {
    if (disposed) return
    if (classifyError(error) === 'network') await loadStep()
    else showToast(error?.message || '交卷失败，请重试')
  } finally {
    busy.value = false
  }
}

function leave() {
  router.replace(`/tasks/${taskId}`)
}

async function loadStep() {
  loading.value = true
  loadError.value = ''
  q.value = undefined
  rules.value = []
  fApi.value = null
  draft.value = undefined
  pending.value = []
  saveError.value = ''
  fillStore.init('', true, {})
  fillStore.versionId = undefined
  try {
    const [qr, sr] = await Promise.all([getQuestionnaire(taskId), getSheet(taskId, true)])
    if (disposed) return
    const data = qr.data as QuestionnaireVo
    const sheet = sr.data as SheetVo | undefined
    if (!data) throw new Error('问卷暂不可填写')
    q.value = data
    returnReason.value = sheet?.returnReason || ''
    if (data.readonly || data.finished) {
      persist()
      return
    }
    const meta = question.value
    if (!meta) throw new Error('未能读取当前题目，请重新读取')
    const key = meta.questionKey
    const saved = sheet?.answers?.[key]
    const serverTime = Number(saved?.clientTime) || 0
    const cached = loadPending(taskId)
    if (cached.items.length && String(cached.versionId) !== String(data.versionId)) {
      showToast('问卷已更新，旧版未同步的答案不会提交到新版，请重新填写')
    }
    const local = pendingForStep(cached, data.versionId, key, serverTime)
    draft.value = local || (saved ? { questionKey: key, value: saved.value, clientTime: serverTime } : undefined)
    pending.value = local ? [local] : []
    fillStore.init(taskId, false, sheet?.attachments || {}, sheet?.uploading || {})
    fillStore.versionId = data.versionId
    rules.value = buildRules(data.renderSchema, meta)
    persist()
    if (local) void flush()
  } catch (error: any) {
    if (disposed) return
    if (error?.code === 403 || error?.response?.status === 403) {
      showToast(error?.message || '问卷已不可填写，请查看任务详情')
      leave()
    } else {
      loadError.value = classifyError(error) === 'network' && !navigator.onLine
        ? '网络已断开，联网后请重新读取进度' : error?.message || '加载失败，请稍后重试'
    }
  } finally {
    loading.value = false
    if (!disposed) window.scrollTo({ top: 0 })
  }
}

async function refreshAccess() {
  if (loading.value || busy.value || disposed || loadError.value) return
  try {
    const task = (await getTask(taskId, true)).data
    if (disposed || busy.value || loading.value) return
    if (!task || ['released', 'gated', 'cancelled'].includes(task.status)) leave()
    else if ((task.visitorStatus === 'submitted') !== !!q.value?.readonly) await loadStep()
  } catch (error) {
    if (!disposed && classifyError(error) === 'server') leave()
  }
}

function onOnline() {
  online.value = true
  if (!loading.value && !busy.value) void flush()
}

function onOffline() {
  online.value = false
}

useTaskRefresh(refreshAccess, () => !!q.value?.readonly)

onMounted(() => {
  window.addEventListener('online', onOnline)
  window.addEventListener('offline', onOffline)
  void loadStep()
})

onBeforeUnmount(() => {
  disposed = true
  if (fillStore.taskId === taskId) {
    fillStore.init('', true, {})
    fillStore.versionId = undefined
  }
  window.removeEventListener('online', onOnline)
  window.removeEventListener('offline', onOffline)
  clearTimeout(timer)
  void flush()
})
</script>

<style scoped>
.fill-page {
  min-height: 100dvh;
  background: var(--surface);
  display: flex;
  flex-direction: column;
}
.loading { padding: var(--space-8) 0; }
.head {
  position: sticky;
  top: 0;
  z-index: 10;
  background: var(--surface-container-lowest);
  padding: var(--space-3) var(--space-4);
  box-shadow: var(--elev-1);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.head-top, .counts {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  font-size: var(--fs-small);
  color: var(--text-secondary);
}
.counts { flex-wrap: wrap; font-variant-numeric: tabular-nums; }
.counts strong { font-size: var(--fs-body); }
.answered { color: var(--color-primary); }
.sync { flex-shrink: 0; color: var(--color-success); }
.sync.warn { color: var(--color-warning); }
.module-title { overflow-wrap: anywhere; font-size: var(--fs-lead); font-weight: 600; color: var(--text-primary); }
.return-box {
  background: var(--color-danger-soft);
  color: var(--color-danger);
  border-radius: var(--radius-md);
  padding: var(--space-2) var(--space-3);
  font-size: var(--fs-small);
  font-weight: 600;
}
.retry { border: 0; background: transparent; margin-left: var(--space-2); color: var(--color-primary); text-decoration: underline; }
.error { color: var(--color-danger); font-size: var(--fs-small); padding: var(--space-3); }
.notice { margin: 0 var(--space-2) var(--space-3); padding: var(--space-3); font-size: var(--fs-small); border-radius: var(--radius-md); background: var(--surface-container); color: var(--text-secondary); }
.finish { text-align: center; color: var(--text-secondary); }
.finish h2 { color: var(--text-primary); font-size: var(--fs-lead); }
.finish .van-icon { margin-top: var(--space-8); }
.lock-note { grid-column: 1 / -1; text-align: center; color: var(--text-secondary); font-size: var(--fs-small); }
.body { flex: 1; padding: var(--space-3) var(--space-2) calc(128px + env(safe-area-inset-bottom)); }
.foot {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 10;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4) calc(var(--space-3) + env(safe-area-inset-bottom));
  background: var(--surface-container-lowest);
  box-shadow: var(--elev-1);
}
@media (min-width: 768px) {
  .head, .body { width: 100%; max-width: 720px; margin: 0 auto; }
  .foot { padding-left: calc((100% - 720px) / 2 + var(--space-4)); padding-right: calc((100% - 720px) / 2 + var(--space-4)); }
}
</style>
