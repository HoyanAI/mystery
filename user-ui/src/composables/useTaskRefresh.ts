import { onBeforeUnmount, onMounted } from 'vue'

/** 后台放行时手机可能还停在原页面。回到前台立即核对，已提交的页面在前台定期核对。 */
export function useTaskRefresh(refresh: () => Promise<void>, shouldPoll: () => boolean) {
  let timer: number | undefined
  let refreshing = false
  async function check() {
    if (document.hidden || refreshing) return
    refreshing = true
    try {
      await refresh()
    } finally {
      refreshing = false
    }
  }
  function restore(event: PageTransitionEvent) {
    if (event.persisted) void check()
  }
  onMounted(() => {
    document.addEventListener('visibilitychange', check)
    window.addEventListener('pageshow', restore)
    timer = window.setInterval(() => { if (shouldPoll()) void check() }, 30000)
  })
  onBeforeUnmount(() => {
    document.removeEventListener('visibilitychange', check)
    window.removeEventListener('pageshow', restore)
    window.clearInterval(timer)
  })
}
