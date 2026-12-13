/**
 * 租户解析工具
 * - 从域名（admin-{code}.xxx）解析租户编码
 * - 本地开发时支持 localStorage 覆盖 或 VITE_DEV_TENANT_CODE
 * - 支持按租户编码动态加载子页面（views/tenant/{code}/{page}.vue），未命中则回退到 root
 */

const HOST_RE = /^admin-([a-z0-9]+)\./;

/**
 * 解析当前访问站点的租户编码。
 *
 * 优先级：
 *   1. 子域名 admin-{code}.xxx
 *   2. localStorage.tenantCodeOverride（开发调试用）
 *   3. import.meta.env.VITE_DEV_TENANT_CODE
 *   4. 默认 'root'
 */
export function resolveTenantCode(): string {
  const host = (typeof window !== 'undefined' && window.location?.hostname) || '';
  const m = host.match(HOST_RE);
  if (m) return m[1];

  const override =
    typeof localStorage !== 'undefined' ? localStorage.getItem('tenantCodeOverride') : null;
  if (override) return override;

  const envCode = (import.meta as any)?.env?.VITE_DEV_TENANT_CODE as string | undefined;
  if (envCode) return envCode;

  return 'root';
}

// 扫描所有可能的租户页面组件
const tenantViews = import.meta.glob('/src/views/tenant/*/*.vue');

export type TenantPage = 'login' | 'dashboard';

/**
 * 按租户编码 + 页面名称，加载对应的 Vue 组件 import 函数。
 * 未匹配到租户专属页面时回退到 /src/views/tenant/root/{page}.vue。
 * 若 root 兜底也不存在，返回 undefined（调用方负责降级）。
 */
export function loadTenantView(
  code: string,
  page: TenantPage
): (() => Promise<unknown>) | undefined {
  const specific = `/src/views/tenant/${code}/${page}.vue`;
  const fallback = `/src/views/tenant/root/${page}.vue`;
  return (tenantViews[specific] ?? tenantViews[fallback]) as
    | (() => Promise<unknown>)
    | undefined;
}
