// 作答本地队列的纯函数：按题合并，同一题保留 clientTime 较新的；不依赖浏览器对象。

export interface AnswerItem {
  questionKey: string
  value: unknown
  /** 毫秒时间戳 */
  clientTime: number
}

export interface PendingState {
  versionId?: number | string
  items: AnswerItem[]
  currentModule: string | null
}

/** 每次只发送一批；发送时的再次请求共用同一个完成信号。 */
export function createAnswerFlusher(sendPending: () => Promise<boolean>): () => Promise<void> {
  let flushing: Promise<void> | null = null
  return function flush() {
    if (flushing) return flushing
    // 先保存进行中的 Promise。空队列、离线和请求异常都在 finally 统一释放。
    flushing = Promise.resolve().then(async () => {
      while (await sendPending()) { /* 发送上一批期间新增的改动 */ }
    }).finally(() => { flushing = null })
    return flushing
  }
}

/** 把 incoming 合并进 base：同一题取 clientTime 大的（相等时取 incoming），结果按 clientTime 升序（同时间保持先来后到） */
export function mergeQueue(base: AnswerItem[], incoming: AnswerItem[]): AnswerItem[] {
  const map = new Map<string, AnswerItem>()
  for (const it of [...base, ...incoming]) {
    const old = map.get(it.questionKey)
    if (!old || it.clientTime >= old.clientTime) map.set(it.questionKey, it)
  }
  return [...map.values()].sort((a, b) => a.clientTime - b.clientTime)
}

/** 发送成功后移除已发送的项；期间同一题又有更新（clientTime 更大）的保留 */
export function removeSent(queue: AnswerItem[], sent: AnswerItem[]): AnswerItem[] {
  const sentTime = new Map(sent.map(s => [s.questionKey, s.clientTime]))
  return queue.filter(q => {
    const t = sentTime.get(q.questionKey)
    return t === undefined || q.clientTime > t
  })
}

export interface SaveResult {
  saved?: string[]
  skipped?: { questionKey: string; serverValue: unknown; serverClientTime: number }[]
  rejected?: { questionKey: string; message: string }[]
}

export interface Applied {
  queue: AnswerItem[]
  skipped: { questionKey: string; serverValue: unknown; serverClientTime: number }[]
  rejected: { questionKey: string; message: string }[]
}

/**
 * 按保存结果逐项处理队列：saved、skipped、rejected 的项都移出（期间又改过的题，clientTime 更大的保留），
 * 结果里没提到的项原样保留；skipped 和 rejected 交给调用方回填与提示。
 */
export function applySaveResult(queue: AnswerItem[], sent: AnswerItem[], result: SaveResult | null | undefined): Applied {
  const saved = result?.saved ?? []
  const skipped = result?.skipped ?? []
  const rejected = result?.rejected ?? []
  const done = new Set([...saved, ...skipped.map(x => x.questionKey), ...rejected.map(x => x.questionKey)])
  const handled = sent.filter(i => done.has(i.questionKey))
  return { queue: removeSent(queue, handled), skipped, rejected }
}

/** 请求失败分类：没有响应（断网、超时）才算网络错误；HTTP 错误和业务错误（code 为数字）算服务端错误 */
export function classifyError(e: any): 'network' | 'server' {
  if (e && typeof e.code === 'number') return 'server'
  if (e?.response) return 'server'
  return 'network'
}

export function queueKey(taskId: string | number): string {
  return `gs:answers:${taskId}`
}

export interface StorageLike {
  getItem(k: string): string | null
  setItem(k: string, v: string): void
  removeItem(k: string): void
}

function browserStorage(): StorageLike | null {
  try {
    return typeof localStorage === 'undefined' ? null : localStorage
  } catch {
    return null
  }
}

/** 读本地队列，任何异常都当空 */
export function loadPending(taskId: string | number, storage: StorageLike | null = browserStorage()): PendingState {
  const empty: PendingState = { items: [], currentModule: null }
  try {
    const raw = storage?.getItem(queueKey(taskId))
    if (!raw) return empty
    const p = JSON.parse(raw)
    const items = Array.isArray(p?.items)
      ? p.items.filter((i: any) => i && typeof i.questionKey === 'string' && typeof i.clientTime === 'number')
      : []
    return { items, currentModule: typeof p?.currentModule === 'string' ? p.currentModule : null, versionId: p?.versionId }
  } catch {
    return empty
  }
}

/** 写本地队列；空队列且没有模块位置时删除；失败静默 */
export function savePending(taskId: string | number, state: PendingState, storage: StorageLike | null = browserStorage()) {
  try {
    if (!storage) return
    if (state.items.length === 0 && !state.currentModule) storage.removeItem(queueKey(taskId))
    else storage.setItem(queueKey(taskId), JSON.stringify(state))
  } catch {
    // 存储不可用（隐私模式、配额）时只靠内存
  }
}
