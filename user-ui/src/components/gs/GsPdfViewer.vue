<template>
  <div ref="root" class="pdf-viewer">
    <van-loading v-if="loading" class="state" vertical>加载中</van-loading>
    <div v-else-if="failed" class="state fail">
      <p>文件打不开，请检查网络后重试</p>
      <van-button size="small" round type="primary" @click="load">重试</van-button>
    </div>
    <div
      v-for="p in pages"
      :key="p.no"
      :ref="el => bind(p.no, el as HTMLElement | null)"
      class="page"
      :data-page="p.no"
      :style="{ height: p.height + 'px' }"
    >
      <span class="no">{{ p.no }} / {{ pages.length }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import type { PDFDocumentProxy, PDFPageProxy, RenderTask } from 'pdfjs-dist/legacy/build/pdf.mjs'

// 手机上不一定能内嵌显示 PDF，这里逐页画成图。
// pdfjs 体积大，进入材料查看时才动态加载；worker 用随包打出的本地文件，不走外网。
// 页面进入可视区才渲染，离开较远就释放画布，避免长文件占满内存。

const props = defineProps<{ src: string }>()
const emit = defineEmits<{ (e: 'error', message: string): void; (e: 'ready'): void }>()

/** 单张画布最多约 500 万像素 */
const MAX_PIXELS = 5_000_000

const root = ref<HTMLElement>()
const loading = ref(true)
const failed = ref(false)
const pages = reactive<{ no: number; height: number }[]>([])

let doc: PDFDocumentProxy | null = null
let observer: IntersectionObserver | null = null
let firstPageObserver: IntersectionObserver | null = null
let firstPageReady = false
let destroyed = false
let loadId = 0
const holders = new Map<number, HTMLElement>()
const rendered = new Map<number, { canvas: HTMLCanvasElement; page: PDFPageProxy; task?: RenderTask }>()
const wanted = new Set<number>()
let busy = false

function bind(no: number, el: HTMLElement | null) {
  if (el) {
    holders.set(no, el)
    observer?.observe(el)
  } else {
    holders.delete(no)
  }
}

async function loadLib() {
  const pdfjs = await import('pdfjs-dist/legacy/build/pdf.min.mjs')
  if (!pdfjs.GlobalWorkerOptions.workerSrc) {
    pdfjs.GlobalWorkerOptions.workerSrc = (await import('pdfjs-dist/legacy/build/pdf.worker.min.mjs?url')).default
  }
  return pdfjs
}

function width() {
  return Math.max(200, root.value?.clientWidth || 320)
}

async function load() {
  const id = ++loadId
  loading.value = true
  failed.value = false
  firstPageReady = false
  await teardown()
  try {
    const pdfjs = await loadLib()
    const task = pdfjs.getDocument({ url: props.src, disableAutoFetch: true, isEvalSupported: false })
    const d = await task.promise
    if (destroyed || id !== loadId) {
      d.destroy()
      return
    }
    doc = d
    // 页面大小不一定相同，先按第一页估高度，渲染到某页时再校正
    const first = await d.getPage(1)
    if (destroyed || id !== loadId) return
    const vp = first.getViewport({ scale: 1 })
    const h = Math.round((width() * vp.height) / vp.width)
    first.cleanup()
    pages.splice(0, pages.length, ...Array.from({ length: d.numPages }, (_, i) => ({ no: i + 1, height: h })))
    loading.value = false
    await nextTick()
    if (destroyed || id !== loadId) return
    observer = new IntersectionObserver(onIntersect, { rootMargin: '800px 0px' })
    holders.forEach(el => observer!.observe(el))
  } catch (e: any) {
    if (destroyed || id !== loadId) return
    loading.value = false
    failed.value = true
    emit('error', e?.message || '文件打不开')
  }
}

function onIntersect(entries: IntersectionObserverEntry[]) {
  for (const en of entries) {
    const no = Number((en.target as HTMLElement).dataset.page)
    if (en.isIntersecting) {
      wanted.add(no)
    } else {
      wanted.delete(no)
      release(no)
    }
  }
  pump()
}

/** 一页一页画，避免同时占用太多内存 */
async function pump() {
  if (busy) return
  busy = true
  try {
    // 每画完一页重新取一次，画的过程中新滚入的页也能轮到
    for (;;) {
      const no = [...wanted].filter(n => !rendered.has(n)).sort((a, b) => a - b)[0]
      if (destroyed || no === undefined) break
      await draw(no)
      // 画失败的页先移出，避免原地反复重试；滚出再滚回来会重新加入
      if (!rendered.has(no)) wanted.delete(no)
    }
  } finally {
    busy = false
  }
}

async function draw(no: number) {
  const d = doc
  const holder = holders.get(no)
  if (!d || !holder) return
  try {
    const page = await d.getPage(no)
    // 等待期间已滚出可视区或已关闭，不再画
    if (d !== doc || !wanted.has(no)) return
    const base = page.getViewport({ scale: 1 })
    const cssScale = width() / base.width
    let ratio = Math.min(window.devicePixelRatio || 1, 2)
    while (ratio > 1 && base.width * base.height * (cssScale * ratio) ** 2 > MAX_PIXELS) ratio -= 0.25
    const vp = page.getViewport({ scale: cssScale * ratio })
    const canvas = document.createElement('canvas')
    canvas.width = Math.floor(vp.width)
    canvas.height = Math.floor(vp.height)
    canvas.style.width = '100%'
    canvas.style.height = 'auto'
    const item: { canvas: HTMLCanvasElement; page: PDFPageProxy; task?: RenderTask } = { canvas, page }
    rendered.set(no, item)
    const ctx = canvas.getContext('2d')
    if (!ctx) throw new Error('画布不可用')
    item.task = page.render({ canvas, canvasContext: ctx, viewport: vp })
    await item.task.promise
    if (rendered.get(no) !== item || d !== doc || destroyed) return
    const p = pages[no - 1]
    if (p) p.height = Math.round((width() * base.height) / base.width)
    holder.appendChild(canvas)
    if (no === 1 && !firstPageReady) {
      // 预渲染使用较大的 rootMargin。另行观察首张已渲染画布实际进入可视区。
      firstPageObserver?.disconnect()
      firstPageObserver = new IntersectionObserver(entries => {
        if (destroyed || firstPageReady || rendered.get(1) !== item) return
        if (entries.some(entry => entry.isIntersecting && entry.intersectionRatio > 0)) {
          firstPageReady = true
          firstPageObserver?.disconnect()
          firstPageObserver = null
          emit('ready')
        }
      })
      firstPageObserver.observe(canvas)
    }
  } catch (e: any) {
    // 单页画失败或被取消：释放这一页，滚出再滚回来会重画
    if (d === doc && !destroyed) {
      release(no)
      if (no === 1 && !firstPageReady && wanted.has(no) && e?.name !== 'RenderingCancelledException') {
        emit('error', 'PDF 首屏加载失败，请重试')
      }
    }
  }
}

function release(no: number) {
  if (no === 1) {
    firstPageObserver?.disconnect()
    firstPageObserver = null
  }
  const item = rendered.get(no)
  if (!item) return
  rendered.delete(no)
  item.task?.cancel()
  item.canvas.remove()
  // 缩小到 0 才会真正释放画布内存（iOS 尤其需要）
  item.canvas.width = 0
  item.canvas.height = 0
  item.page.cleanup()
}

async function teardown() {
  observer?.disconnect()
  observer = null
  wanted.clear()
  for (const no of [...rendered.keys()]) release(no)
  pages.splice(0, pages.length)
  const d = doc
  doc = null
  if (d) await d.destroy().catch(() => {})
}

onMounted(load)
onBeforeUnmount(() => {
  destroyed = true
  teardown()
})
</script>

<style scoped>
.pdf-viewer { display: flex; flex-direction: column; gap: var(--space-2); width: 100%; }
.state { padding: var(--space-8) 0; text-align: center; color: var(--text-secondary); font-size: var(--fs-small); }
.fail { display: flex; flex-direction: column; align-items: center; gap: var(--space-3); }
.page {
  position: relative;
  width: 100%;
  background: var(--surface-container-lowest);
  box-shadow: var(--elev-1);
  overflow: hidden;
}
.page :deep(canvas) { display: block; }
.no {
  position: absolute;
  right: var(--space-2);
  bottom: var(--space-1);
  font-size: var(--fs-caption);
  color: var(--text-muted);
}
</style>
