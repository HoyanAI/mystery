/**
 * 用户端租户解析：兼容两种本地开发访问方式：
 *   - {code}.base.tld
 *   - admin-{code}.base.tld
 *
 * 生产环境推荐用户端使用 {code}.base.tld；
 * 这里兼容 admin- 前缀，是为了避免联调时使用管理端子域打开用户端时丢失租户上下文。
 *
 * 当 hostname 段数 < 3（例如 localhost / 127.0.0.1 / 裸 lvh.me）
 * 视为"未指定租户"，由调用方（登录页）展示错误提示，不做兜底 root。
 */

/**
 * 解析当前访问站点的租户编码。
 * 匹配失败时返回空串，由调用方处理。
 */
export function resolveTenantCode(): string {
  if (typeof window === 'undefined') return ''
  const host = (window.location.hostname || '').toLowerCase()
  const parts = host.split('.')

  if (parts.length >= 3) {
    const subdomain = parts[0]
    const code = subdomain.startsWith('admin-') ? subdomain.slice(6) : subdomain
    if (/^[a-z0-9]+$/.test(code)) return code
  }

  // localhost / 两段域名：允许 localStorage 覆盖便于本地调试
  const override =
    typeof localStorage !== 'undefined' ? localStorage.getItem('tenantCodeOverride') : null
  if (override && /^[a-z0-9]+$/.test(override)) return override

  return ''
}
