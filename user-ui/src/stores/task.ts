import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { listTasks, type TaskVo } from '@/api/task'

/** 任务列表缓存：底部导航徽标（待补正数）与任务列表共用 */
export const useTaskStore = defineStore('task', () => {
  const list = ref<TaskVo[]>([])
  const loaded = ref(false)

  const returnedCount = computed(() => list.value.filter(t => t.visitorStatus === 'returned').length)

  async function refresh() {
    const res = await listTasks()
    list.value = (res.data as TaskVo[]) || []
    loaded.value = true
  }

  function reset() {
    list.value = []
    loaded.value = false
  }

  return { list, loaded, returnedCount, refresh, reset }
})
