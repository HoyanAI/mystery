import { defineStore } from 'pinia';
import { ref } from 'vue';
import axios from 'axios';
import { resolveTenantCode } from '@/utils/tenant';

/**
 * 多租户品牌配置（来自后端 GET /tenant/brand）
 */
export interface TenantBrand {
  tenantId?: string;
  tenantCode: string;
  brandName?: string;
  logoUrl?: string;
  loginMode: 'PASSWORD_ONLY' | 'SSO_ONLY' | 'BOTH';
  ssoPlatforms: string[];
}

/**
 * 兜底品牌配置：保证 UI 不会因为 API 失败而崩溃
 */
function fallbackBrand(code: string): TenantBrand {
  return {
    tenantCode: code,
    loginMode: 'BOTH',
    ssoPlatforms: []
  };
}

export const useTenantStore = defineStore('tenant', () => {
  const code = ref<string>(resolveTenantCode());
  const brand = ref<TenantBrand | null>(null);
  const loaded = ref(false);
  // true 表示明确确认"该域名未配置任何租户"，用于阻止 SPA 挂载
  const invalid = ref(false);

  /**
   * 拉取当前租户品牌信息。
   * - 直接走 raw axios（绕过 service 响应拦截器，避免 ElNotification 弹错误通知）
   * - 业务码 / HTTP 状态码 404、400 视为"租户不存在" → 标记 invalid
   * - 网络故障 / 5xx 不阻断 SPA 挂载，仅退回到兜底品牌
   */
  const loadBrand = async (): Promise<TenantBrand | null> => {
    if (loaded.value) return brand.value;
    const baseURL = (import.meta as any).env?.VITE_APP_BASE_API ?? '';
    try {
      const resp = await axios.get(baseURL + '/tenant/brand', { timeout: 8000 });
      const body = resp?.data;
      if (body?.code === 200 && body?.data?.tenantId) {
        brand.value = {
          ...fallbackBrand(code.value),
          ...body.data,
          ssoPlatforms: body.data.ssoPlatforms ?? []
        };
      } else if (body?.code === 404 || body?.code === 400) {
        invalid.value = true;
        brand.value = fallbackBrand(code.value);
      } else {
        brand.value = fallbackBrand(code.value);
      }
    } catch (err: any) {
      const status = err?.response?.status;
      if (status === 404 || status === 400) {
        invalid.value = true;
      }
      brand.value = fallbackBrand(code.value);
    }
    loaded.value = true;
    return brand.value;
  };

  return {
    code,
    brand,
    loaded,
    invalid,
    loadBrand
  };
});
