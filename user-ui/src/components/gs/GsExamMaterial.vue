<template>
  <div class="exam-material">
    <van-loading v-if="loading" class="state" vertical>正在打开</van-loading>
    <div v-else-if="error" class="state fail">
      <p>{{ error }}</p>
      <van-button size="small" round type="primary" @click="open">重试</van-button>
    </div>
    <template v-else-if="src">
      <video
        v-if="material.kind === 'video'"
        :src="src"
        class="video"
        controls
        playsinline
        preload="metadata"
        @error="onMediaError"
      />
      <GsPdfViewer v-else :key="reloadKey" :src="src" @error="onMediaError" />
    </template>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { fetchBlob } from '@/api/attachment'
import { openMaterial, type ExamMaterialVo, type ExamTarget } from '@/api/exam'
import GsPdfViewer from '@/components/gs/GsPdfViewer.vue'

// 打开材料：后端返回地址并记录“已看”。
// http 开头是对象存储的签名地址，直接用；否则是本服务的相对地址，要带令牌取回再生成临时地址。

const props = defineProps<{ target: ExamTarget; material: Pick<ExamMaterialVo, 'materialId' | 'kind' | 'title'> }>()
const emit = defineEmits<{ (e: 'opened'): void }>()

const loading = ref(true)
const error = ref('')
const src = ref('')
const reloadKey = ref(0)
let blobUrl = ''
let ctrl: AbortController | null = null

function freeBlob() {
  if (blobUrl) URL.revokeObjectURL(blobUrl)
  blobUrl = ''
}

async function open() {
  ctrl?.abort()
  const mine = new AbortController()
  ctrl = mine
  loading.value = true
  error.value = ''
  src.value = ''
  freeBlob()
  try {
    const res = await openMaterial(props.target, props.material.materialId)
    const url = String(res.data || '')
    if (!url) throw new Error('没有拿到材料地址')
    emit('opened')
    if (/^https?:\/\//i.test(url)) {
      if (!mine.signal.aborted) src.value = url
    } else {
      const blob = await fetchBlob(url, mine.signal)
      if (mine.signal.aborted) return
      blobUrl = URL.createObjectURL(blob)
      src.value = blobUrl
    }
    reloadKey.value++
  } catch (e: any) {
    if (!mine.signal.aborted) error.value = e?.message || '材料打不开，请检查网络后重试'
  } finally {
    if (ctrl === mine) loading.value = false
  }
}

/** 签名地址可能过期，重试时重新向后端要地址 */
function onMediaError() {
  src.value = ''
  error.value = '材料加载失败，请重试'
}

onMounted(open)
onBeforeUnmount(() => {
  ctrl?.abort()
  freeBlob()
})
</script>

<style scoped>
.exam-material { width: 100%; }
.state { padding: var(--space-8) 0; text-align: center; color: var(--text-secondary); font-size: var(--fs-small); }
.fail { display: flex; flex-direction: column; align-items: center; gap: var(--space-3); }
.video { width: 100%; max-height: 70vh; background: #000; border-radius: var(--radius-md); } /* ui-token-ok: 视频底色用纯黑 */
</style>
