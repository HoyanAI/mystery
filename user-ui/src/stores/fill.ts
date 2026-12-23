import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { AttachmentVo, UploadingVo } from '@/api/task'

/** 填写页与附件题组件共享的状态：每个模块一页，页面切换时附件列表不能丢 */
export const useFillStore = defineStore('fill', () => {
  const taskId = ref<string>('')
  const versionId = ref<number | string>()
  const readonly = ref(false)
  const attachments = ref<Record<string, AttachmentVo[]>>({})
  /** 服务端记录的未完成上传 */
  const partial = ref<Record<string, UploadingVo[]>>({})
  /** 正在上传的题（上传中切换页面会中断，需要拦一下） */
  const uploading = ref<Record<string, boolean>>({})

  function init(id: string, ro: boolean, initial: Record<string, AttachmentVo[]>, partialInit: Record<string, UploadingVo[]> = {}) {
    taskId.value = id
    readonly.value = ro
    attachments.value = { ...initial }
    partial.value = { ...partialInit }
    uploading.value = {}
  }
  function list(key: string): AttachmentVo[] {
    return attachments.value[key] || []
  }
  function setList(key: string, items: AttachmentVo[]) {
    attachments.value = { ...attachments.value, [key]: items }
  }
  function partialList(key: string): UploadingVo[] {
    return partial.value[key] || []
  }
  function setPartial(key: string, items: UploadingVo[]) {
    partial.value = { ...partial.value, [key]: items }
  }
  function setUploading(key: string, on: boolean) {
    uploading.value = { ...uploading.value, [key]: on }
  }
  function isUploading() {
    return Object.values(uploading.value).some(Boolean)
  }
  return { taskId, versionId, readonly, attachments, partial, uploading, init, list, setList, partialList, setPartial, setUploading, isUploading }
})
