<template>
  <div class="fill-page">
    <van-loading v-if="loading" class="loading" vertical>加载中</van-loading>
    <van-empty v-else-if="loadError" :description="loadError">
      <van-button round size="small" @click="router.replace(`/tasks/${taskId}`)">返回任务</van-button>
    </van-empty>

    <template v-else>
      <header class="head">
        <div class="head-top">
          <span class="progress-text">第 {{ pageNo }} / {{ visibleModules.length }} 页</span>
          <span class="sync" :class="{ warn: pendingCount > 0 || halted || rejectedCount > 0 }">
            {{ syncText }}
            <a v-if="halted" class="retry" @click="retry">重试</a>
          </span>
        </div>
        <van-progress :percentage="percent" :show-pivot="false" stroke-width="4" />
        <div class="module-title">{{ currentModule?.title }}</div>
        <div v-if="returnReason && !readonly" class="return-box">退回原因：{{ returnReason }}</div>
        <div v-if="readonly" class="readonly-box">只读查看，不可修改</div>
      </header>

      <main class="body">
        <form-create-mobile
          v-if="rules.length"
          :key="currentModuleKey"
          v-model:api="fApi"
          :rule="rules"
          :option="formOption"
          @mounted="onFormMounted"
          @change="onChange"
        />
        <van-empty v-else description="本页没有题目" />
      </main>

      <footer class="foot">
        <van-button round plain :disabled="pageNo <= 1" @click="go(-1)">上一页</van-button>
        <van-button v-if="!isLast" round type="primary" @click="go(1)">下一页</van-button>
        <van-button v-else-if="!readonly" round type="primary" :loading="submitting" @click="onSubmit">提交</van-button>
        <van-button v-else round type="primary" @click="router.replace(`/tasks/${taskId}`)">返回</van-button>
      </footer>
    </template>

    <van-popup v-model:show="missingShow" position="bottom" round :style="{ maxHeight: '70%' }">
      <div class="missing">
        <div class="missing-title">还有 {{ missing.length }} 项未完成，点击跳转到对应题目</div>
        <van-cell-group :border="false">
          <van-cell
            v-for="m in missing"
            :key="m.questionKey"
            :title="m.title"
            :label="m.reason"
            is-link
            @click="jumpTo(m.questionKey)"
          />
        </van-cell-group>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, shallowRef } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import {
  getQuestionnaire,
  getSheet,
  getTask,
  saveAnswers,
  submitTask,
  type MissingItem,
  type QuestionMeta,
  type QuestionnaireVo
} from '@/api/task'
import { useFillStore } from '@/stores/fill'
import { useTaskStore } from '@/stores/task'
import { useTaskRefresh } from '@/composables/useTaskRefresh'
import { isReleased } from '@/utils/task'
import { computeJumps } from '@/utils/jump'
import { prepareDictationUpload } from '@/utils/dictation'
import { moduleRules, type PageRule } from '@/utils/renderRules'
import {
  applySaveResult,
  classifyError,
  createAnswerFlusher,
  loadPending,
  mergeQueue,
  savePending,
  type AnswerItem,
  type PendingState
} from '@/utils/answerQueue'

const DEBOUNCE_MS = 500

const route = useRoute()
const router = useRouter()
const fillStore = useFillStore()
const taskStore = useTaskStore()
const taskId = String(route.params.id)
// 已提交的任务或带 ?readonly=1 进入时只读：禁用输入、不保存
const readonly = ref(route.query.readonly === '1')

const loading = ref(true)
const loadError = ref('')
const q = shallowRef<QuestionnaireVo | null>(null)
const returnReason = ref('')
const answers = reactive<Record<string, { value: unknown; clientTime: number }>>({})
const currentModuleKey = ref('')
const fApi = ref<any>(null)
// form-create 监听每题规则的 value，程序填入时需要深层响应式。
const rules = ref<PageRule[]>([])
const submitting = ref(false)
const missing = ref<MissingItem[]>([])
const missingShow = ref(false)

const pending = reactive<PendingState>({ items: [], currentModule: null })
const pendingCount = computed(() => pending.items.length)
const online = ref(typeof navigator === 'undefined' ? true : navigator.onLine)
const lastError = ref(false)
/** 服务端拒绝整批（HTTP 或业务错误）后停止自动重试，用户再改动或点重试才再发 */
const halted = ref(false)
/** 被服务端拒绝的题：题目标识 → 原因 */
const rejected = reactive<Record<string, string>>({})
const rejectedCount = computed(() => Object.keys(rejected).length)
const syncText = computed(() => {
  if (readonly.value) return ''
  if (halted.value) return `${pendingCount.value} 项保存失败`
  if (rejectedCount.value) return `${rejectedCount.value} 道题未保存`
  if (pendingCount.value === 0) return '已保存'
  return online.value && !lastError.value ? '保存中…' : `${pendingCount.value} 项待同步`
})

const formOption = { submitBtn: false, resetBtn: false }

const questionMap = computed(() => {
  const m = new Map<string, QuestionMeta>()
  q.value?.questions.forEach(x => m.set(x.questionKey, x))
  return m
})

const jump = computed(() => {
  const values: Record<string, unknown> = {}
  for (const [k, v] of Object.entries(answers)) values[k] = v.value
  return computeJumps(q.value?.modules || [], q.value?.questions || [], values)
})
const visibleModules = computed(() => (q.value?.modules || []).filter(m => !jump.value.skippedModules.has(m.moduleKey)))
const currentModule = computed(() => q.value?.modules.find(m => m.moduleKey === currentModuleKey.value))
const pageNo = computed(() => visibleModules.value.findIndex(m => m.moduleKey === currentModuleKey.value) + 1)
const isLast = computed(() => pageNo.value >= visibleModules.value.length)
const percent = computed(() =>
  visibleModules.value.length ? Math.round((pageNo.value / visibleModules.value.length) * 100) : 0
)

// ---- 渲染 ----
function buildRules(moduleKey: string): PageRule[] {
  const list = moduleRules(q.value?.renderSchema || [], moduleKey)
  for (const r of list) {
    const key = r.field as string
    const meta = key ? questionMap.value.get(key) : undefined
    if (meta?.attachment || r.type === 'gsAttachment') {
      r.type = 'gsAttachment'
      r.props = { questionKey: key, setting: meta?.attachment || null }
      delete r.value
      continue
    }
    if (key && answers[key] !== undefined) r.value = answers[key].value
    if (readonly.value) r.props = { ...(r.props || {}), disabled: true }
  }
  // 口述入口紧跟在题目后；被服务端拒绝的题，在题下方显示原因
  return list.flatMap(r => {
    const key = r.field as string
    const out: PageRule[] = [r]
    if (key && canDictate(key, r)) out.push(dictationRule(key))
    if (key && rejected[key]) out.push(rejectRule(key))
    return out
  })
}

/** 口述入口：开放题（text、textarea）且题目开启转写，非只读 */
function canDictate(key: string, r: PageRule): boolean {
  const meta = questionMap.value.get(key)
  if (readonly.value || !meta?.transcribe) return false
  return (meta.kind === 'text' || meta.kind === 'textarea') && r.type !== 'gsAttachment'
}

function dictationRule(key: string): PageRule {
  return {
    type: 'gsDictation',
    name: 'dict_' + key,
    hidden: jump.value.skipped.has(key),
    props: {
      taskId,
      versionId: q.value?.versionId,
      questionKey: key,
      getValue: () => answers[key]?.value,
      beforeUpload: () => prepareDictationUpload(flush, () => ({
        unsynced: pendingCount.value > 0 || rejectedCount.value > 0,
        writable: !readonly.value && !jump.value.skipped.has(key)
      })),
      onFill: (text: string) => fillAnswer(key, text)
    }
  }
}

/** 口述填入：写入题目控件，并与手动输入走同一条保存路径 */
function fillAnswer(key: string, text: string) {
  if (readonly.value) return
  try {
    fApi.value?.setValue(key, text)
  } catch {
    // 控件不在当前页时仍记录答案，翻页回来按 answers 回填
  }
  recordAnswer(key, text)
}

function rejectRule(key: string): PageRule {
  return { type: 'div', name: 'rej_' + key, class: 'gs-reject', children: [rejected[key]] }
}

function showReject(key: string) {
  try {
    fApi.value?.append(rejectRule(key), key)
  } catch {
    // 渲染器拒绝追加时，翻页回来会按规则重建
  }
}

function clearReject(key: string) {
  if (!(key in rejected)) return
  delete rejected[key]
  try {
    const r = fApi.value?.getRule('rej_' + key)
    if (r) fApi.value.removeRule(r)
  } catch {
    // 已经不在当前页
  }
}

function showModule(moduleKey: string) {
  fApi.value = null
  rules.value = buildRules(moduleKey)
  currentModuleKey.value = moduleKey
  pending.currentModule = moduleKey
  persist()
  moduleDirty = true
  schedule(null)
}

function onFormMounted(api: any) {
  if (api) fApi.value = api
  applyHidden()
}

/** 用渲染器的隐藏接口隐藏被跳过的题 */
function applyHidden() {
  const api = fApi.value
  if (!api) return
  for (const r of rules.value) {
    const key = r.field as string
    if (!key) continue
    try {
      api.hidden(jump.value.skipped.has(key), key)
    } catch {
      // 字段尚未就绪时忽略，下一次变化会再算
    }
    try {
      const d = api.getRule('dict_' + key)
      if (d) d.hidden = jump.value.skipped.has(key)
    } catch {
      // 没有口述入口或不在当前页
    }
  }
}

function onChange(field: string, value: unknown, _rule: unknown, _api: unknown, setFlag: boolean) {
  if (setFlag || readonly.value) return
  recordAnswer(field, value)
}

function recordAnswer(field: string, value: unknown) {
  const meta = questionMap.value.get(field)
  if (!meta || meta.attachment) return
  const clientTime = Math.max(Date.now(), (answers[field]?.clientTime ?? 0) + 1)
  const item: AnswerItem = { questionKey: field, value: value === undefined ? null : value, clientTime }
  answers[field] = { value: item.value, clientTime: item.clientTime }
  clearReject(field)
  halted.value = false
  pending.items = mergeQueue(pending.items, [item])
  persist()
  applyHidden()
  schedule(field)
}

// ---- 保存与本地队列 ----
const timers = new Map<string, ReturnType<typeof setTimeout>>()
let moduleDirty = false

function persist() {
  savePending(taskId, { versionId: q.value?.versionId, items: pending.items, currentModule: pending.currentModule })
}

function schedule(key: string | null) {
  if (readonly.value) return
  const k = key ?? '__module__'
  clearTimeout(timers.get(k))
  timers.set(k, setTimeout(() => { timers.delete(k); flush() }, DEBOUNCE_MS))
}

/** 把本地队列按序补传；同时只有一个请求在飞，期间的新变化在其后再发一轮 */
const flush = createAnswerFlusher(async () => {
  if (readonly.value || halted.value || (pending.items.length === 0 && !moduleDirty)) return false
  if (!navigator.onLine) {
    online.value = false
    return false
  }
  const queued = pending.items
  const items = queued.map(i => ({ ...i }))
  const mod = pending.currentModule
  try {
    const res = await saveAnswers(taskId, { versionId: q.value?.versionId, items, currentModule: mod })
    const editedWhileSaving = pending.items !== queued
    const applied = applySaveResult(pending.items, items, res?.data)
    pending.items = applied.queue
    moduleDirty = pending.currentModule !== mod
    lastError.value = pending.items.length > 0 && !editedWhileSaving
    persist()
    handleApplied(applied)
    return editedWhileSaving || moduleDirty
  } catch (e: any) {
    if (classifyError(e) === 'network') {
      lastError.value = true
    } else {
      halted.value = true
      showToast(e?.message || '保存失败')
    }
    return false
  }
})

/** 处理保存结果：skipped 用服务端值回填，rejected 在题下显示原因并只提示一次 */
function handleApplied(a: ReturnType<typeof applySaveResult>) {
  for (const sk of a.skipped) {
    if (pending.items.some(i => i.questionKey === sk.questionKey)) continue
    answers[sk.questionKey] = { value: sk.serverValue, clientTime: Number(sk.serverClientTime) || 0 }
    try {
      fApi.value?.setValue(sk.questionKey, sk.serverValue)
    } catch {
      // 不在当前页，翻页时按 answers 回填
    }
  }
  if (a.skipped.length) applyHidden()
  const rejectedCurrent = a.rejected.filter(rj => !pending.items.some(i => i.questionKey === rj.questionKey))
  if (rejectedCurrent.length) {
    for (const rj of rejectedCurrent) {
      const had = rj.questionKey in rejected
      rejected[rj.questionKey] = rj.message
      if (!had) showReject(rj.questionKey)
    }
    const first = rejectedCurrent[0]
    showToast(`${rejectedCurrent.length} 道题未保存：${questionMap.value.get(first.questionKey)?.title || first.questionKey}，${first.message}`)
  }
}

function retry() {
  halted.value = false
  lastError.value = false
  flush()
}

function onOnline() {
  online.value = true
  lastError.value = false
  if (readonly.value) void refreshAccess()
  if (!halted.value) flush()
}
function onOffline() {
  online.value = false
}

// ---- 翻页与提交 ----
function guardUploading(): boolean {
  if (fillStore.isUploading()) {
    showToast('附件正在上传，请等待完成或先暂停')
    return true
  }
  return false
}

function go(delta: number) {
  if (guardUploading()) return
  const list = visibleModules.value
  const i = list.findIndex(m => m.moduleKey === currentModuleKey.value)
  const next = list[i + delta]
  if (next) {
    showModule(next.moduleKey)
    window.scrollTo({ top: 0 })
  }
}

function jumpTo(questionKey: string) {
  const meta = questionMap.value.get(questionKey)
  missingShow.value = false
  if (!meta) return
  if (guardUploading()) return
  if (meta.moduleKey !== currentModuleKey.value) showModule(meta.moduleKey)
}

async function onSubmit() {
  if (guardUploading()) return
  submitting.value = true
  try {
    timers.forEach(t => clearTimeout(t))
    timers.clear()
    await flush()
    if (rejectedCount.value > 0) {
      showToast('有题目未能保存，请先修改这些题')
      const k = Object.keys(rejected)[0]
      jumpTo(k)
      return
    }
    if (pending.items.length > 0) {
      showToast(halted.value ? '有作答保存失败，请点“重试”后再提交' : '作答尚未同步到服务器，请联网后再提交')
      return
    }
    try {
      await submitTask(taskId, q.value?.versionId)
    } catch (e: any) {
      const list = e?.data?.missing
      if (Array.isArray(list) && list.length) {
        missing.value = list
        missingShow.value = true
      } else {
        // 请求封装对提交不自动提示，非缺项的失败在这里提示一次
        showToast(e?.message || '提交失败')
      }
      return
    }
    showToast('提交成功')
    taskStore.refresh().catch(() => {})
    router.replace(`/tasks/${taskId}`)
  } finally {
    submitting.value = false
  }
}

// ---- 已打开的答卷也要在放行后收回 ----
let disposed = false

function closeContent(released: boolean) {
  readonly.value = true
  loadError.value = released ? '任务已放行，仅可查看任务摘要' : '暂时无法核实访问权限，请返回任务重试'
  missingShow.value = false
  missing.value = []
  rules.value = []
  q.value = null
  fApi.value = null
  Object.keys(answers).forEach(key => delete answers[key])
  fillStore.init('', true, {})
  fillStore.versionId = undefined
  if (released) {
    pending.items = []
    pending.currentModule = null
    persist()
    void router.replace(`/tasks/${taskId}`)
  }
}

async function refreshAccess() {
  if (loading.value || loadError.value || disposed) return
  try {
    const task = (await getTask(taskId, true)).data
    if (disposed || loadError.value) return
    if (!task || isReleased(task) || ['gated', 'cancelled'].includes(task.status)) {
      closeContent(!!task && isReleased(task))
    }
  } catch (error) {
    // 可写任务允许离线作答。已提交只读页无法确认权限时先收起内容。
    if (!disposed && !loadError.value && (readonly.value || classifyError(error) === 'server')) closeContent(false)
  }
}

useTaskRefresh(refreshAccess, () => readonly.value && !!q.value)

// ---- 进入 ----
onMounted(async () => {
  window.addEventListener('online', onOnline)
  window.addEventListener('offline', onOffline)
  try {
    const [qr, sr] = await Promise.all([getQuestionnaire(taskId), getSheet(taskId)])
    if (disposed) return
    const qv = qr.data as QuestionnaireVo
    const sheet = sr.data
    if (!qv || !qv.modules?.length) {
      loadError.value = '问卷暂不可填写'
      return
    }
    q.value = qv
    fillStore.versionId = qv.versionId
    if (qv.readonly) readonly.value = true
    returnReason.value = sheet?.returnReason || ''
    fillStore.init(taskId, readonly.value, sheet?.attachments || {}, sheet?.uploading || {})

    // 服务端已存作答与本地未同步队列合并，同一题取较新的
    const server: AnswerItem[] = Object.entries(sheet?.answers || {}).map(([k, v]: [string, any]) => ({
      questionKey: k, value: v.value, clientTime: Number(v.clientTime) || 0
    }))
    const cached = loadPending(taskId)
    const changed = cached.versionId != null && String(cached.versionId) !== String(qv.versionId)
    if (changed && cached.items.length) showToast('本轮问卷已更新，旧版未同步的答案不会提交到新版，请重新填写')
    const local = changed ? { items: [], currentModule: null } : cached
    for (const it of mergeQueue(server, local.items)) answers[it.questionKey] = { value: it.value, clientTime: it.clientTime }
    pending.items = readonly.value ? [] : local.items
    pending.currentModule = local.currentModule

    const start = [local.currentModule, sheet?.currentModule].find(
      k => k && qv.modules.some(m => m.moduleKey === k) && !jump.value.skippedModules.has(k)
    ) as string | undefined
    const first = start || visibleModules.value[0]?.moduleKey
    if (!first) {
      loadError.value = '问卷没有可填写的内容'
      return
    }
    showModule(first)
    moduleDirty = false
    flush()
  } catch (error: any) {
    if (disposed) return
    if (error?.code === 403) {
      await router.replace(`/tasks/${taskId}`)
    } else {
      loadError.value = error?.message || '加载失败，请稍后重试'
    }
  } finally {
    loading.value = false
  }
})

onBeforeUnmount(() => {
  disposed = true
  if (fillStore.taskId === taskId) {
    fillStore.init('', true, {})
    fillStore.versionId = undefined
  }
  window.removeEventListener('online', onOnline)
  window.removeEventListener('offline', onOffline)
  timers.forEach(t => clearTimeout(t))
  timers.clear()
  flush()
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
.head-top { display: flex; justify-content: space-between; font-size: var(--fs-small); color: var(--text-secondary); }
.sync { color: var(--color-success); }
.sync.warn { color: var(--color-warning); }
.module-title { font-size: var(--fs-lead); font-weight: 600; color: var(--text-primary); }
.return-box {
  background: var(--color-danger-soft);
  color: var(--color-danger);
  border-radius: var(--radius-md);
  padding: var(--space-2) var(--space-3);
  font-size: var(--fs-small);
  font-weight: 600;
}
.retry { margin-left: var(--space-2); color: var(--color-primary); text-decoration: underline; }
.body :deep(.gs-reject) { color: var(--color-danger); font-size: var(--fs-caption); padding: 0 var(--space-4) var(--space-2); }
.readonly-box { font-size: var(--fs-small); color: var(--text-muted); }
.body { flex: 1; padding: var(--space-3) var(--space-2) calc(80px + env(safe-area-inset-bottom)); }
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
  box-shadow: 0 -2px 12px rgba(10, 14, 24, 0.05);
}
.missing { padding: var(--space-4) 0; }
.missing-title { padding: 0 var(--space-4) var(--space-2); font-weight: 600; color: var(--color-danger); font-size: var(--fs-small); }
@media (min-width: 768px) {
  .head, .body { width: 100%; max-width: 720px; margin: 0 auto; }
  .foot { padding-left: calc((100% - 720px) / 2 + var(--space-4)); padding-right: calc((100% - 720px) / 2 + var(--space-4)); }
}
</style>
