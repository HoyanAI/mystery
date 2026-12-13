import { computed, onBeforeUnmount, ref } from 'vue'
import { showToast } from 'vant'
import { sendSmsCode, type SmsScene } from '@/api/auth'
import { isMobile } from '@/utils/validate'

const COUNTDOWN_SECONDS = 60

/** 发送短信验证码并维持 60 秒倒计时 */
export function useSmsCode(scene: SmsScene) {
  const left = ref(0)
  const sending = ref(false)
  let timer: ReturnType<typeof setInterval> | undefined

  const text = computed(() => (left.value > 0 ? `${left.value}s 后重发` : '获取验证码'))
  const disabled = computed(() => sending.value || left.value > 0)

  function startCountdown() {
    left.value = COUNTDOWN_SECONDS
    timer = setInterval(() => {
      left.value -= 1
      if (left.value <= 0) stop()
    }, 1000)
  }

  function stop() {
    if (timer) clearInterval(timer)
    timer = undefined
    left.value = 0
  }

  async function send(mobile: string) {
    if (disabled.value) return
    if (!isMobile(mobile)) {
      showToast('请输入正确的手机号')
      return
    }
    sending.value = true
    try {
      await sendSmsCode(mobile, scene)
      showToast('验证码已发送')
      startCountdown()
    } catch {
      /* 错误提示已由请求拦截器处理 */
    } finally {
      sending.value = false
    }
  }

  onBeforeUnmount(stop)

  return { text, disabled, send }
}
