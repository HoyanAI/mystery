import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { listInvitations, type InvitationVo } from '@/api/invitation'
import { canRespond } from '@/utils/invitation'

/** 邀请列表缓存：底部导航徽标、首页提示、邀请页、详情页共用 */
export const useInvitationStore = defineStore('invitation', () => {
  const list = ref<InvitationVo[]>([])
  const loaded = ref(false)
  let sessionVersion = 0

  const pendingCount = computed(() => list.value.filter(i => canRespond(i)).length)

  async function refresh() {
    const version = sessionVersion
    const res = await listInvitations()
    if (version !== sessionVersion) return
    list.value = (res.data as InvitationVo[]) || []
    loaded.value = true
  }

  function reset() {
    sessionVersion++
    list.value = []
    loaded.value = false
  }

  return { list, loaded, pendingCount, refresh, reset }
})
