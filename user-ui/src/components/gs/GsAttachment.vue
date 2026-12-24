<template>
  <div class="gs-attachment">
    <div v-if="!valid" class="bad">题目格式设置有误，请联系前台</div>
    <template v-else>
      <div class="tip">
        {{ kindText }}，支持 {{ setting!.accept.join('、') }}，最多 {{ setting!.maxCount }} 个，单个不超过 2 GB
      </div>

      <ul class="items">
        <li v-for="a in list" :key="String(a.attachmentId)" class="item">
          <div class="preview">
            <img v-if="setting!.kind === 'image' && urlOf(a)" :src="urlOf(a)" :alt="a.fileName" class="thumb" @error="onMediaError" />
            <audio v-else-if="setting!.kind === 'audio' && urlOf(a)" :src="urlOf(a)" controls preload="none" class="media" @error="onMediaError" />
            <video v-else-if="setting!.kind === 'video' && urlOf(a)" :src="urlOf(a)" controls playsinline preload="metadata" class="media" @error="onMediaError" />
            <a v-else-if="urlOf(a)" :href="urlOf(a)" target="_blank" rel="noopener" class="link">打开文件</a>
            <van-button v-else-if="a.previewUrl" size="small" :loading="previewing[String(a.attachmentId)]" @click="loadPreview(a)">
              加载预览
            </van-button>
          </div>
          <div class="row">
            <span class="name">{{ a.fileName }}</span>
            <span class="size">{{ sizeText(a.fileSize) }}</span>
            <van-button v-if="!readonly" size="mini" type="danger" plain @click="remove(a)">删除</van-button>
          </div>
        </li>

        <li v-for="p in partialRows" :key="'p' + String(p.attachmentId)" class="item">
          <div class="row">
            <span class="name">{{ p.fileName }}</span>
            <span class="size">{{ sizeText(p.fileSize) }}</span>
            <van-button v-if="!readonly" size="mini" type="danger" plain @click="removePartial(p)">删除</van-button>
          </div>
          <div class="state">未完成（已传 {{ p.uploadedParts }}/{{ p.partCount }} 片），重新选择该文件可继续上传</div>
        </li>

        <li v-for="j in jobs" :key="j.id" class="item">
          <div class="row">
            <span class="name">{{ j.name }}</span>
            <span class="size">{{ sizeText(j.size) }}</span>
          </div>
          <van-progress :percentage="j.progress" :show-pivot="true" stroke-width="6" />
          <div class="row">
            <span class="state" :class="{ err: j.status === 'error' }">{{ jobText(j) }}</span>
            <span class="btns">
              <van-button v-if="j.status === 'uploading'" size="mini" plain @click="pause(j)">暂停</van-button>
              <van-button v-if="j.status === 'paused' || j.status === 'error'" size="mini" type="primary" plain @click="run(j)">
                继续
              </van-button>
              <van-button size="mini" plain @click="cancel(j)">取消</van-button>
            </span>
          </div>
        </li>
      </ul>

      <div v-if="!readonly" class="pick">
        <van-button size="small" type="primary" plain :disabled="full" @click="input?.click()">
          {{ full ? '已达数量上限' : '选择文件' }}
        </van-button>
        <input ref="input" type="file" class="file" :accept="acceptAttr(setting!.accept)" :multiple="setting!.maxCount > 1" @change="onPick" />
      </div>
      <div v-if="jobs.length" class="warn">上传未完成前请不要离开本页，离开会暂停上传，重新选择同一文件可从断点继续。</div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { showToast } from 'vant'
import {
  completeAttachment,
  deleteAttachment,
  fetchBlob,
  getAttachment,
  initAttachment,
  partUrls,
  putPart
} from '@/api/attachment'
import { getSheet, type AttachmentSetting, type AttachmentVo, type UploadingVo } from '@/api/task'
import { useFillStore } from '@/stores/fill'
import {
  MAX_FILE_SIZE,
  acceptAttr,
  backoffMs,
  fingerprint,
  fitWithin,
  guessContentType,
  matchesAccept,
  missingParts,
  recordUsable,
  resumeAction,
  shouldCompress,
  splitParts
} from '@/utils/upload'
import { getRecord, putRecord, removeRecord } from '@/utils/uploadRecord'

const props = defineProps<{
  /** 由填写页写进规则的题目标识与附件设置 */
  questionKey: string
  setting?: AttachmentSetting | null
}>()

interface Job {
  id: number
  name: string
  size: number
  progress: number
  status: 'uploading' | 'paused' | 'error'
  error: string
  fp: string
  blob: File
  attachmentId?: string
  ctrl?: AbortController
}

const store = useFillStore()
const input = ref<HTMLInputElement>()
const jobs = reactive<Job[]>([])
/** 附件编号 → 预览地址，离开答卷时取消下载并释放所有临时地址。 */
const blobUrls = reactive<Record<string, string>>({})
const previewing = reactive<Record<string, boolean>>({})
const previewController = new AbortController()
let mediaRetried = false
let seq = 0

const setting = computed(() => props.setting || null)
const valid = computed(() => !!setting.value && Array.isArray(setting.value.accept) && setting.value.accept.length > 0)
const readonly = computed(() => store.readonly)
const list = computed(() => store.list(props.questionKey))
const partialRows = computed(() => store.partialList(props.questionKey))
const full = computed(() => !!setting.value && list.value.length + jobs.length >= setting.value.maxCount)
const kindText = computed(
  () => ({ image: '图片', audio: '音频', video: '视频', document: '文档' } as Record<string, string>)[setting.value?.kind || ''] || '附件'
)

const processing = ref(0)
watch(
  () => processing.value > 0 || jobs.length > 0,
  on => store.setUploading(props.questionKey, on),
  { flush: 'sync' }
)

function sizeText(n: number) {
  if (n >= 1024 * 1024 * 1024) return (n / 1024 / 1024 / 1024).toFixed(2) + ' GB'
  if (n >= 1024 * 1024) return (n / 1024 / 1024).toFixed(1) + ' MB'
  return Math.max(1, Math.round(n / 1024)) + ' KB'
}
function urlOf(a: AttachmentVo) {
  const id = String(a.attachmentId)
  if (blobUrls[id]) return blobUrls[id]
  // 以 / 开头的地址需要令牌，等 blob 取回来再显示
  if (a.previewUrl && !a.previewUrl.startsWith('/')) return a.previewUrl
  return ''
}

function revokeUrl(id: string) {
  if (blobUrls[id]) {
    URL.revokeObjectURL(blobUrls[id])
    delete blobUrls[id]
  }
}

async function loadPreview(a: AttachmentVo) {
  const id = String(a.attachmentId)
  const signal = previewController.signal
  if (signal.aborted || previewing[id] || blobUrls[id] || !a.previewUrl?.startsWith('/')) return
  previewing[id] = true
  try {
    const blob = await fetchBlob(a.previewUrl, signal)
    if (!signal.aborted && list.value.some(item => String(item.attachmentId) === id)) {
      blobUrls[id] = URL.createObjectURL(blob)
    }
  } catch (error: any) {
    if (!signal.aborted) showToast(error?.message || '附件暂不可预览')
  } finally {
    delete previewing[id]
  }
}

// 音视频与文档可能很大，按需加载，避免一进答卷就同时下载全部文件。
watch(list, items => {
  if (setting.value?.kind === 'image') items.forEach(loadPreview)
}, { immediate: true })

/** 绝对地址（S3）预览失败多半是签名地址过期：重新拉一次 sheet，只重试一次 */
function onMediaError() {
  if (mediaRetried) return
  mediaRetried = true
  refreshList()
}
function jobText(j: Job) {
  if (j.status === 'uploading') return `上传中 ${j.progress}%`
  if (j.status === 'paused') return '已暂停'
  return j.error || '上传失败，可点继续重试'
}

async function loadBitmap(file: File): Promise<{ src: CanvasImageSource; w: number; h: number; close: () => void }> {
  try {
    const bmp = await createImageBitmap(file, { imageOrientation: 'from-image' })
    return { src: bmp, w: bmp.width, h: bmp.height, close: () => bmp.close() }
  } catch {
    const url = URL.createObjectURL(file)
    const img = new Image()
    await new Promise<void>((resolve, reject) => {
      img.onload = () => resolve()
      img.onerror = () => reject(new Error('图片无法读取'))
      img.src = url
    })
    return { src: img, w: img.naturalWidth, h: img.naturalHeight, close: () => URL.revokeObjectURL(url) }
  }
}

/** 图片压到 720P（长边 ≤1280、短边 ≤720）并输出 JPEG；失败时原样上传 */
async function compressImage(file: File): Promise<File> {
  try {
    const bm = await loadBitmap(file)
    try {
      const { width, height, scale } = fitWithin(bm.w, bm.h)
      if (scale === 1 && file.type === 'image/jpeg') return file
      const canvas = document.createElement('canvas')
      canvas.width = width
      canvas.height = height
      const ctx = canvas.getContext('2d')
      if (!ctx) return file
      ctx.drawImage(bm.src, 0, 0, width, height)
      const blob = await new Promise<Blob | null>(r => canvas.toBlob(r, 'image/jpeg', 0.8))
      if (!blob) return file
      const name = file.name.replace(/\.[^.]+$/, '') + '.jpg'
      return new File([blob], name, { type: 'image/jpeg', lastModified: file.lastModified })
    } finally {
      bm.close()
    }
  } catch {
    return file
  }
}

async function onPick(e: Event) {
  const el = e.target as HTMLInputElement
  const files = Array.from(el.files || [])
  el.value = ''
  processing.value++
  try {
    for (const f of files) await addFile(f)
  } finally {
    processing.value--
  }
}

async function addFile(file: File) {
  const s = setting.value
  if (!s || !valid.value) return
  if (list.value.length + jobs.length >= s.maxCount) return showToast(`最多上传 ${s.maxCount} 个`)
  if (file.size > MAX_FILE_SIZE) return showToast('文件超过 2 GB，无法上传')
  if (file.size === 0) return showToast('文件是空的')
  if (!matchesAccept(file, s.accept)) return showToast(`格式不符，仅支持 ${s.accept.join('、')}`)
  // 指纹按用户选择的原文件算，续传时同一文件得到同一指纹
  const fp = fingerprint(file, props.questionKey)
  const blob = shouldCompress(s.kind, s.accept) ? await compressImage(file) : file
  if (previewController.signal.aborted) return
  if (jobs.some(j => j.fp === fp)) return showToast('该文件正在上传')
  const job = reactive<Job>({
    id: ++seq, name: blob.name, size: blob.size, progress: 0, status: 'uploading', error: '', fp, blob
  })
  jobs.push(job)
  run(job)
}

function sleep(ms: number, signal: AbortSignal) {
  return new Promise<void>(resolve => {
    const t = setTimeout(resolve, ms)
    signal.addEventListener('abort', () => { clearTimeout(t); resolve() }, { once: true })
  })
}

async function uploadPart(job: Job, id: string, partNumber: number, range: { start: number; end: number }, signal: AbortSignal) {
  for (let attempt = 0; ; attempt++) {
    if (signal.aborted) return null
    try {
      const urls = (await partUrls(id, [partNumber])).data as { partNumber: number; url: string }[]
      const url = urls.find(u => u.partNumber === partNumber)?.url
      if (!url) throw new Error('没有拿到上传地址')
      return await putPart(url, job.blob.slice(range.start, range.end), signal)
    } catch (e) {
      if (signal.aborted) return null
      if (attempt >= 3) throw e
      await sleep(backoffMs(attempt), signal)
    }
  }
}

async function run(job: Job) {
  const s = setting.value!
  const ctrl = new AbortController()
  job.ctrl = ctrl
  job.status = 'uploading'
  job.error = ''
  const taskId = store.taskId
  try {
    let id = job.attachmentId
    let partSize = 0
    let partCount = 0
    let uploaded: number[] = []
    let rec = getRecord(taskId, job.fp)
    if (!id && recordUsable(rec, job.blob.size)) {
      try {
        const st = (await getAttachment(rec!.attachmentId)).data
        const action = resumeAction(st.status)
        if (action === 'done') {
          // 已经完成：刷新列表即可
          removeRecord(taskId, job.fp)
          await refreshList()
          drop(job)
          return
        }
        if (action === 'restart') {
          // 已清理或状态不对：作废本地记录，重新 init
          rec = null
          removeRecord(taskId, job.fp)
        } else {
          id = String(rec!.attachmentId)
          partSize = st.partSize
          partCount = st.partCount
          // merging：分片都在服务端，直接再调一次 complete
          uploaded = action === 'complete'
            ? Array.from({ length: st.partCount }, (_, i) => i + 1)
            : st.uploadedParts || []
        }
      } catch {
        rec = null
        removeRecord(taskId, job.fp)
      }
    } else if (!id && rec) {
      removeRecord(taskId, job.fp)
      rec = null
    }
    if (!id) {
      const init = (await initAttachment({
        versionId: store.versionId,
        taskId,
        questionKey: props.questionKey,
        fileName: job.blob.name,
        fileSize: job.blob.size,
        contentType: guessContentType(job.blob)
      })).data
      id = String(init.attachmentId)
      partSize = init.partSize
      partCount = init.partCount
      rec = { attachmentId: id, fileSize: job.blob.size, etags: {} }
      putRecord(taskId, job.fp, rec)
    } else if (!partSize) {
      const st = (await getAttachment(id)).data
      partSize = st.partSize
      partCount = st.partCount
      uploaded = st.uploadedParts || []
    }
    job.attachmentId = id
    store.setPartial(props.questionKey, store.partialList(props.questionKey).filter(p => String(p.attachmentId) !== id))
    const etags: Record<string, string> = { ...(rec?.etags || {}) }
    const ranges = splitParts(job.blob.size, partSize)
    const total = ranges.length || partCount
    let doneBytes = ranges.filter(r => uploaded.includes(r.partNumber)).reduce((a, r) => a + (r.end - r.start), 0)
    job.progress = Math.floor((doneBytes / job.blob.size) * 100)

    const todo = missingParts(total, uploaded)
    let cursor = 0
    let failure: unknown = null
    const worker = async () => {
      while (!ctrl.signal.aborted && !failure) {
        const n = todo[cursor++]
        if (n === undefined) return
        const range = ranges[n - 1]
        try {
          const etag = await uploadPart(job, id!, n, range, ctrl.signal)
          if (etag === null) return
          etags[String(n)] = etag
          putRecord(taskId, job.fp, { attachmentId: id!, fileSize: job.blob.size, etags })
          doneBytes += range.end - range.start
          job.progress = Math.min(99, Math.floor((doneBytes / job.blob.size) * 100))
        } catch (e) {
          failure = e
        }
      }
    }
    await Promise.all([worker(), worker(), worker()])
    if (failure) throw failure
    if (ctrl.signal.aborted) {
      job.status = 'paused'
      return
    }

    const parts = Array.from({ length: total }, (_, i) => ({ partNumber: i + 1, etag: etags[String(i + 1)] ?? '' }))
    const done = (await completeAttachment(id, parts)).data || {}
    removeRecord(taskId, job.fp)
    const vo: AttachmentVo = {
      attachmentId: id,
      fileName: done.fileName || job.blob.name,
      fileSize: done.fileSize ?? job.blob.size,
      contentType: done.contentType || guessContentType(job.blob),
      status: 'saved',
      previewUrl: done.previewUrl
    }
    revokeUrl(id)
    if (ctrl.signal.aborted) return
    blobUrls[id] = URL.createObjectURL(job.blob)
    // 按附件编号替换，不追加重复项
    store.setList(props.questionKey, [...store.list(props.questionKey).filter(x => String(x.attachmentId) !== id), vo])
    drop(job)
  } catch (e: any) {
    if (ctrl.signal.aborted) {
      job.status = 'paused'
    } else {
      job.status = 'error'
      job.error = navigator.onLine === false ? '网络已断开，恢复后自动继续' : e?.message || '上传失败'
    }
  }
}

async function refreshList() {
  try {
    const sheet = (await getSheet(store.taskId)).data
    if (previewController.signal.aborted) return
    store.setList(props.questionKey, sheet?.attachments?.[props.questionKey] || [])
    store.setPartial(props.questionKey, sheet?.uploading?.[props.questionKey] || [])
  } catch {
    // 刷新失败不影响上传流程
  }
}

function drop(job: Job) {
  const i = jobs.findIndex(j => j.id === job.id)
  if (i >= 0) jobs.splice(i, 1)
}
function pause(job: Job) {
  job.ctrl?.abort()
}
async function cancel(job: Job) {
  processing.value++
  try {
    job.ctrl?.abort()
    if (job.attachmentId) await deleteAttachment(job.attachmentId)
    drop(job)
    removeRecord(store.taskId, job.fp)
  } catch {
    job.status = 'error'
    job.error = '取消失败，请重试'
  } finally {
    processing.value--
  }
}
async function removePartial(p: UploadingVo) {
  try {
    await deleteAttachment(p.attachmentId)
    store.setPartial(props.questionKey, store.partialList(props.questionKey).filter(x => x.attachmentId !== p.attachmentId))
  } catch {
    // 请求封装已提示
  }
}
async function remove(a: AttachmentVo) {
  processing.value++
  try {
    await deleteAttachment(a.attachmentId)
    revokeUrl(String(a.attachmentId))
    store.setList(props.questionKey, store.list(props.questionKey).filter(x => x.attachmentId !== a.attachmentId))
  } catch {
    // 请求封装已提示
  } finally {
    processing.value--
  }
}

function onOnline() {
  jobs.filter(j => j.status === 'error').forEach(run)
}
onMounted(() => window.addEventListener('online', onOnline))
onBeforeUnmount(() => {
  previewController.abort()
  window.removeEventListener('online', onOnline)
  jobs.forEach(j => j.ctrl?.abort())
  store.setUploading(props.questionKey, false)
  Object.keys(blobUrls).forEach(revokeUrl)
})
</script>

<style scoped>
.gs-attachment { display: flex; flex-direction: column; gap: var(--space-2); width: 100%; }
.bad { color: var(--color-danger); font-size: var(--fs-small); font-weight: 600; }
.tip { font-size: var(--fs-caption); color: var(--text-muted); }
.items { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--space-2); }
.item {
  background: var(--surface-container-low);
  border-radius: var(--radius-md);
  padding: var(--space-3);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.thumb { max-width: 100%; max-height: 180px; border-radius: var(--radius-sm); object-fit: contain; }
.media { width: 100%; max-height: 240px; }
.link { color: var(--color-primary); font-size: var(--fs-small); }
.row { display: flex; align-items: center; gap: var(--space-2); font-size: var(--fs-small); }
.name { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--text-primary); }
.size { color: var(--text-muted); font-size: var(--fs-caption); }
.state { flex: 1; color: var(--text-secondary); font-size: var(--fs-caption); }
.state.err { color: var(--color-danger); }
.btns { display: flex; gap: var(--space-2); }
.file { display: none; }
.warn { font-size: var(--fs-caption); color: var(--color-warning); }
</style>
