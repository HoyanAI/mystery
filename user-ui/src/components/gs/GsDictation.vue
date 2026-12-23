<template>
  <div class="gs-dictation">
    <van-button size="small" plain type="primary" icon="volume-o" @click="open">口述</van-button>

    <van-popup :show="show" position="bottom" round teleport="body" :style="{ maxHeight: '85%' }" @update:show="onShowChange" @closed="onClosed">
      <div class="panel">
        <div class="title">口述转写</div>

        <div v-if="uploadError" class="unavail">{{ uploadError }}</div>

        <!-- 录音区：当前没有进行中的结果时显示 -->
        <section v-if="!current && !unavailable" class="rec">
          <template v-if="recSupported && !fallback">
            <div class="clock" :class="{ live: recState === 'recording' }">{{ formatClock(elapsed) }}</div>
            <div class="hint">最长 {{ MAX_RECORD_SEC / 60 }} 分钟</div>
            <div class="btns">
              <van-button v-if="recState === 'idle'" round type="primary" icon="volume-o" @click="startRec">开始录音</van-button>
              <template v-else>
                <van-button v-if="recState === 'recording'" round plain @click="pauseRec">暂停</van-button>
                <van-button v-else round plain type="primary" @click="resumeRec">继续</van-button>
                <van-button round type="primary" :loading="uploading" @click="stopRec(true)">停止并转写</van-button>
              </template>
            </div>
            <a v-if="recState === 'idle'" class="link" @click="pickFile">改为选择录音文件</a>
          </template>
          <template v-else>
            <div class="hint">{{ fallbackHint }}</div>
            <van-button round type="primary" :loading="uploading" @click="pickFile">选择录音文件</van-button>
          </template>
          <input ref="fileInput" type="file" accept="audio/*" class="file" @change="onFile" />
        </section>

        <!-- 当前结果 -->
        <section v-else-if="current" class="result">
          <div v-if="current.status === 'transcribing'" class="state">
            <van-loading size="20" /> 转写中…
          </div>
          <div v-else-if="current.status === 'failed'" class="state err">
            {{ dictationError(current.error, '转写失败') }}
          </div>
          <template v-else>
            <div class="label">转写原文（可修改）</div>
            <van-field v-model="draft" type="textarea" rows="4" autosize class="box" />
            <div class="label">整理结果</div>
            <div class="organized">{{ current.organized || '（无）' }}</div>
            <div class="btns">
              <van-button round plain :loading="organizing" @click="reorganize">重新整理</van-button>
              <van-button round type="primary" :disabled="!current.organized" @click="fill(current.organized!)">填入答案</van-button>
            </div>
          </template>
          <div v-if="timedOut" class="state">转写较慢，可稍后在历史记录里查看</div>
          <a class="link" @click="reset">重新录音</a>
        </section>

        <section v-if="history.length" class="history">
          <div class="label">本题历史记录</div>
          <ul>
            <li v-for="h in history" :key="String(h.dictationId)" class="h-item">
              <div class="h-head">
                <span>{{ h.createTime || '' }}</span>
                <span class="h-status" :class="h.status">{{ statusText(h.status) }}</span>
              </div>
              <template v-if="h.status === 'done'">
                <div class="h-text">{{ h.organized || h.transcript }}</div>
                <div class="btns">
                  <van-button size="mini" plain @click="view(h)">查看原文</van-button>
                  <van-button size="mini" plain type="primary" @click="fill(h.organized || h.transcript || '')">填入</van-button>
                </div>
              </template>
              <div v-else-if="h.status === 'failed' && h.dictationId !== current?.dictationId" class="h-text err">{{ h.error || '转写失败' }}</div>
              <van-button v-else-if="h.status === 'transcribing'" size="mini" plain @click="view(h)">刷新</van-button>
            </li>
          </ul>
        </section>

        <van-button block round plain class="close" @click="requestClose">关闭</van-button>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { showConfirmDialog, showToast } from 'vant'
import {
  createDictation, getDictation, listDictations, organizeDictation, type DictationVo
} from '@/api/dictation'
import {
  MAX_RECORD_SEC, POLL_INTERVAL_MS, POLL_MAX_MS, DICTATION_UNAVAILABLE, dictationError, elapsedSec, extForType, formatClock, normalizeDuration,
  pickRecordType, pollDecision, reachedLimit
} from '@/utils/dictation'

const props = defineProps<{
  taskId: string
  versionId?: number | string
  questionKey: string
  /** 读该题当前答案，用于判断是否要确认覆盖 */
  getValue?: () => unknown
  /** 上传前同步影响显隐的作答；返回提示时停止请求 */
  beforeUpload?: () => Promise<string | null>
  /** 把文本写入该题并走填写页的保存路径 */
  onFill?: (text: string) => void
}>()

const show = ref(false)
const uploadError = ref('')
const unavailable = computed(() => uploadError.value === DICTATION_UNAVAILABLE)
const current = ref<DictationVo | null>(null)
const draft = ref('')
const history = ref<DictationVo[]>([])
const uploading = ref(false)
const organizing = ref(false)
const timedOut = ref(false)
const fallback = ref(false)
const fallbackHint = ref('当前环境不能直接录音，请选择一段录音文件')
const fileInput = ref<HTMLInputElement | null>(null)

const recSupported = typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getUserMedia && typeof MediaRecorder !== 'undefined'
const recState = ref<'idle' | 'recording' | 'paused'>('idle')
const elapsed = ref(0)
let recorder: MediaRecorder | null = null
let stream: MediaStream | null = null
let chunks: Blob[] = []
let tick: ReturnType<typeof setInterval> | null = null
let pollTimer: ReturnType<typeof setTimeout> | null = null
let pollToken = 0
let discard = false
let startedAt = 0
let pausedAt = 0
let pausedTotal = 0

function calcElapsed(): number {
  return elapsedSec(startedAt, Date.now(), pausedTotal, pausedAt)
}

const emptyAnswer = computed(() => {
  const v = props.getValue?.()
  return v === undefined || v === null || String(v).trim() === ''
})

function statusText(s: string) {
  return s === 'done' ? '已完成' : s === 'failed' ? '失败' : '转写中'
}

async function open() {
  show.value = true
  uploadError.value = ''
  loadHistory()
}

async function loadHistory() {
  try {
    const res = await listDictations(props.taskId, props.questionKey)
    history.value = Array.isArray(res?.data) ? res.data : []
  } catch {
    history.value = []
  }
}

// ---- 录音 ----
function releaseStream() {
  stream?.getTracks().forEach(t => t.stop())
  stream = null
}

function clearTick() {
  if (tick) clearInterval(tick)
  tick = null
}

async function startRec() {
  try {
    stream = await navigator.mediaDevices.getUserMedia({ audio: true })
  } catch {
    fallback.value = true
    fallbackHint.value = '无法使用麦克风（可能未授权），请选择一段录音文件'
    return
  }
  const type = pickRecordType(t => MediaRecorder.isTypeSupported(t))
  try {
    recorder = type ? new MediaRecorder(stream, { mimeType: type }) : new MediaRecorder(stream)
  } catch {
    releaseStream()
    fallback.value = true
    return
  }
  chunks = []
  discard = false
  recorder.ondataavailable = e => { if (e.data && e.data.size > 0) chunks.push(e.data) }
  recorder.onstop = onRecorderStop
  recorder.start(1000)
  elapsed.value = 0
  startedAt = Date.now()
  pausedAt = 0
  pausedTotal = 0
  recState.value = 'recording'
  startTick()
}

function startTick() {
  clearTick()
  tick = setInterval(() => {
    elapsed.value = calcElapsed()
    if (reachedLimit(elapsed.value)) {
      showToast('已达最长录音时长，自动停止')
      stopRec(true)
    }
  }, 1000)
}

function pauseRec() {
  if (recorder?.state === 'recording') {
    recorder.pause()
    pausedAt = Date.now()
    clearTick()
    recState.value = 'paused'
  }
}

function resumeRec() {
  if (recorder?.state === 'paused') {
    recorder.resume()
    pausedTotal += Date.now() - pausedAt
    pausedAt = 0
    recState.value = 'recording'
    startTick()
  }
}

function stopRec(upload: boolean) {
  discard = !upload
  clearTick()
  if (recorder && recorder.state !== 'inactive') elapsed.value = calcElapsed()
  if (recorder && recorder.state !== 'inactive') {
    uploading.value = upload
    recorder.stop()
  } else {
    releaseStream()
    recState.value = 'idle'
  }
}

async function onRecorderStop() {
  const type = recorder?.mimeType || chunks[0]?.type || ''
  const dur = elapsed.value
  releaseStream()
  recorder = null
  recState.value = 'idle'
  if (discard || chunks.length === 0) {
    chunks = []
    elapsed.value = 0
    uploading.value = false
    return
  }
  const blob = new Blob(chunks, { type })
  chunks = []
  elapsed.value = 0
  await upload(blob, `dictation.${extForType(type)}`, normalizeDuration(dur))
}

// ---- 文件退化 ----
function pickFile() {
  fileInput.value?.click()
}

async function onFile(e: Event) {
  const el = e.target as HTMLInputElement
  const f = el.files?.[0]
  el.value = ''
  if (!f) return
  uploading.value = true
  const dur = await audioDuration(f)
  await upload(f, `dictation.${extForType(f.type)}`, normalizeDuration(dur))
}

function audioDuration(f: Blob): Promise<number> {
  return new Promise(resolve => {
    const url = URL.createObjectURL(f)
    const a = document.createElement('audio')
    let done = false
    const finish = (v: number) => {
      if (done) return
      done = true
      URL.revokeObjectURL(url)
      resolve(v)
    }
    a.preload = 'metadata'
    a.onloadedmetadata = () => finish(a.duration)
    a.onerror = () => finish(NaN)
    setTimeout(() => finish(NaN), 3000)
    a.src = url
  })
}

// ---- 上传与轮询 ----
async function upload(file: Blob, name: string, durationSec: number) {
  uploading.value = true
  timedOut.value = false
  uploadError.value = ''
  try {
    const syncError = await props.beforeUpload?.()
    if (!show.value) return
    if (syncError) {
      uploadError.value = syncError
      return
    }
    const res = await createDictation({ taskId: props.taskId, versionId: props.versionId, questionKey: props.questionKey, durationSec, file, fileName: name })
    const d = res?.data as DictationVo
    current.value = { ...d, questionKey: props.questionKey, status: d?.status || 'transcribing' }
    draft.value = ''
    poll(d.dictationId)
  } catch (e: any) {
    const msg: string = e?.message || ''
    if (e?.response?.status === 413 || /status code 413/.test(msg)) {
      uploadError.value = '录音文件过大（不超过 20 MB）'
    } else {
      uploadError.value = dictationError(msg, '口述上传失败')
    }
  } finally {
    uploading.value = false
  }
}

function applyResult(d: DictationVo) {
  current.value = d
  if (d.status === 'done') draft.value = d.transcript || ''
}

function poll(id: number | string) {
  stopPoll()
  const token = ++pollToken
  const t0 = Date.now()
  const step = async () => {
    if (token !== pollToken) return
    let d: DictationVo | null = null
    try {
      d = (await getDictation(id))?.data as DictationVo
    } catch {
      // 网络抖动，下一轮再试
    }
    if (token !== pollToken) return
    if (d) applyResult(d)
    const act = pollDecision(d?.status ?? 'transcribing', Date.now() - t0, POLL_MAX_MS)
    if (act === 'done') {
      loadHistory()
    } else if (act === 'timeout') {
      timedOut.value = true
      loadHistory()
    } else {
      pollTimer = setTimeout(step, POLL_INTERVAL_MS)
    }
  }
  pollTimer = setTimeout(step, POLL_INTERVAL_MS)
}

function stopPoll() {
  pollToken++
  if (pollTimer) clearTimeout(pollTimer)
  pollTimer = null
}

async function reorganize() {
  if (!current.value) return
  organizing.value = true
  try {
    const edited = draft.value !== (current.value.transcript || '')
    const res = await organizeDictation(current.value.dictationId, edited ? draft.value : undefined)
    // 只更新整理结果，保留访问员编辑的原文
    current.value = { ...current.value, organized: (res?.data as DictationVo)?.organized ?? null }
  } catch (e: any) {
    showToast(dictationError(e?.message, '整理失败'))
  } finally {
    organizing.value = false
  }
}

async function view(h: DictationVo) {
  let d = h
  if (h.status === 'transcribing') {
    try {
      d = (await getDictation(h.dictationId))?.data as DictationVo
    } catch {
      return
    }
    loadHistory()
    if (d.status === 'transcribing') {
      current.value = d
      timedOut.value = false
      poll(d.dictationId)
      return
    }
  }
  stopPoll()
  timedOut.value = false
  applyResult(d)
}

async function fill(text: string) {
  if (!text.trim()) return
  if (!emptyAnswer.value) {
    try {
      await showConfirmDialog({ title: '覆盖已有答案', message: '该题已有内容，填入后将被覆盖，是否继续？' })
    } catch {
      return
    }
  }
  props.onFill?.(text)
  showToast('已填入答案')
  show.value = false
}

async function confirmDiscard(): Promise<boolean> {
  if (recState.value === 'idle') return true
  try {
    await showConfirmDialog({ title: '放弃本次录音？', message: '关闭后当前录音将丢失。' })
    return true
  } catch {
    return false
  }
}

async function onShowChange(v: boolean) {
  if (v) {
    show.value = true
    return
  }
  if (await confirmDiscard()) show.value = false
}

function requestClose() {
  onShowChange(false)
}

function reset() {
  stopPoll()
  current.value = null
  uploadError.value = ''
  timedOut.value = false
  draft.value = ''
}

function onClosed() {
  stopAll()
}

function stopAll() {
  stopPoll()
  clearTick()
  discard = true
  if (recorder && recorder.state !== 'inactive') {
    try { recorder.stop() } catch { /* 已停止 */ }
  }
  releaseStream()
  recState.value = 'idle'
  elapsed.value = 0
  uploading.value = false
}

onBeforeUnmount(stopAll)
</script>

<style scoped>
.gs-dictation { padding: 0 var(--space-4) var(--space-2); }
.panel { padding: var(--space-4); display: flex; flex-direction: column; gap: var(--space-3); }
.title { font-size: var(--fs-lead); font-weight: 600; color: var(--text-primary); }
.unavail { color: var(--color-danger); background: var(--color-danger-soft); border-radius: var(--radius-md); padding: var(--space-2) var(--space-3); font-size: var(--fs-small); }
.rec, .result { display: flex; flex-direction: column; align-items: center; gap: var(--space-3); }
.result { align-items: stretch; }
.clock { font-size: var(--fs-stat); font-family: var(--font-mono); color: var(--text-primary); }
.clock.live { color: var(--color-danger); }
.hint { font-size: var(--fs-caption); color: var(--text-muted); }
.btns { display: flex; gap: var(--space-3); justify-content: center; flex-wrap: wrap; }
.link { color: var(--color-primary); font-size: var(--fs-small); text-decoration: underline; text-align: center; }
.file { display: none; }
.state { display: flex; align-items: center; gap: var(--space-2); color: var(--text-secondary); font-size: var(--fs-small); }
.state.err { color: var(--color-danger); }
.label { font-size: var(--fs-small); color: var(--text-secondary); font-weight: 600; }
.box { background: var(--surface-container-low); border-radius: var(--radius-md); }
.organized { background: var(--surface-container-low); border-radius: var(--radius-md); padding: var(--space-3); white-space: pre-wrap; font-size: var(--fs-body); color: var(--text-primary); }
.history ul { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--space-2); }
.h-item { background: var(--surface-container-low); border-radius: var(--radius-md); padding: var(--space-3); display: flex; flex-direction: column; gap: var(--space-2); }
.h-head { display: flex; justify-content: space-between; font-size: var(--fs-caption); color: var(--text-muted); }
.h-status.done { color: var(--color-success); }
.h-status.failed { color: var(--color-danger); }
.h-text { font-size: var(--fs-small); color: var(--text-primary); white-space: pre-wrap; display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden; }
.h-text.err { color: var(--color-danger); }
.close { margin-top: var(--space-2); }
</style>
