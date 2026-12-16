// 口述转写的纯函数：录音类型选择、扩展名、时长上限、轮询判断。

export const MAX_RECORD_SEC = 600
export const POLL_INTERVAL_MS = 1500
export const POLL_MAX_MS = 60000

const PREFERRED_TYPES = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg']

/** 按优先级选浏览器支持的录音类型，都不支持返回空串（交给浏览器默认） */
export function pickRecordType(isSupported: (t: string) => boolean): string {
  for (const t of PREFERRED_TYPES) {
    try {
      if (isSupported(t)) return t
    } catch {
      // 个别浏览器对参数抛错，当作不支持
    }
  }
  return ''
}

/** 按文件或录音类型取扩展名：webm / ogg / m4a / mp3 / wav，未知按 webm */
export function extForType(type: string): string {
  const t = (type || '').toLowerCase().split(';')[0].trim()
  if (t === 'audio/webm' || t === 'video/webm') return 'webm'
  if (t === 'audio/ogg' || t === 'application/ogg') return 'ogg'
  if (t === 'audio/mp4' || t === 'audio/x-m4a' || t === 'audio/m4a' || t === 'audio/aac') return 'm4a'
  if (t === 'audio/mpeg' || t === 'audio/mp3') return 'mp3'
  if (t === 'audio/wav' || t === 'audio/x-wav' || t === 'audio/wave') return 'wav'
  return 'webm'
}

/** 是否到达录音时长上限 */
export function reachedLimit(elapsedSec: number, max = MAX_RECORD_SEC): boolean {
  return elapsedSec >= max
}

/** 上报时长：取整、至少 1 秒；取不到（NaN、Infinity、非正数）按 1 秒 */
export function normalizeDuration(sec: number): number {
  if (!Number.isFinite(sec) || sec <= 0) return 1
  return Math.max(1, Math.round(sec))
}

export function isFinished(status: string | undefined | null): boolean {
  return status === 'done' || status === 'failed'
}

/** 轮询是否应结束：状态已终结，或已超过最长等待 */
export function pollDecision(status: string | undefined | null, elapsedMs: number, maxMs = POLL_MAX_MS): 'done' | 'timeout' | 'continue' {
  if (isFinished(status)) return 'done'
  return elapsedMs >= maxMs ? 'timeout' : 'continue'
}

export function formatClock(sec: number): string {
  const s = Math.max(0, Math.floor(sec))
  return `${String(Math.floor(s / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`
}

/** 真实已录时长（秒）：开始到现在扣除累计暂停；正在暂停时，当前这段暂停也扣除 */
export function elapsedSec(startMs: number, nowMs: number, pausedTotalMs: number, pausedAtMs = 0): number {
  const curPause = pausedAtMs > 0 ? nowMs - pausedAtMs : 0
  return Math.max(0, Math.floor((nowMs - startMs - pausedTotalMs - curPause) / 1000))
}
export const DICTATION_UNAVAILABLE = '口述转写服务未开通，请手工填写'

/** 同步拒绝和异步转写失败都使用同一套提示。 */
export function dictationError(reason: string | null | undefined, action: string): string {
  if (reason === DICTATION_UNAVAILABLE) return DICTATION_UNAVAILABLE
  return reason ? `${action}：${reason}，可手工填写` : `${action}，请重试或手工填写`
}

/** 先等待作答同步，再读取最新显隐状态。 */
export async function prepareDictationUpload(
  flush: () => Promise<void>,
  readState: () => { unsynced: boolean; writable: boolean }
): Promise<string | null> {
  await flush()
  const { unsynced, writable } = readState()
  if (unsynced) return '作答尚未同步，请同步后再上传录音'
  return writable ? null : '当前题目不可作答'
}
