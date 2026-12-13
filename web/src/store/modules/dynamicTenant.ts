import { defineStore } from 'pinia';
import { ref } from 'vue';

/**
 * 超级管理员动态租户切换 store
 * <p>
 * 选中的 tenantId 会持久化到 localStorage，axios 请求拦截器每次读取并注入
 * 到请求头 X-Tenant-Dynamic，由后端 TenantResolveFilter 仅在当次请求内生效。
 * <p>
 * 关闭浏览器/清缓存/登出（清 token）都能让该状态自然失效，无需后端清理。
 */
const STORAGE_KEY = 'dynamicTenantId';

export const useDynamicTenantStore = defineStore('dynamicTenant', () => {
  const tenantId = ref<string>(localStorage.getItem(STORAGE_KEY) || '');

  const setTenant = (id: string) => {
    tenantId.value = id || '';
    if (id) {
      localStorage.setItem(STORAGE_KEY, id);
    } else {
      localStorage.removeItem(STORAGE_KEY);
    }
  };

  const clearTenant = () => setTenant('');

  return { tenantId, setTenant, clearTenant };
});
