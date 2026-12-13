import { defineStore } from 'pinia'
import { ref } from 'vue'
import request from '@/utils/request'
import { resolveTenantCode } from '@/utils/tenant'

/**
 * 多租户品牌信息（来自后端 GET /tenant/brand）
 */
export interface TenantBrand {
  tenantId?: string
  tenantCode: string
  brandName?: string
  logoUrl?: string
  loginMode?: 'PASSWORD_ONLY' | 'SSO_ONLY' | 'BOTH'
  ssoPlatforms?: string[]
}

export type TenantLoadError = 'NO_CODE' | 'NOT_FOUND' | 'NETWORK'

export const useTenantStore = defineStore('tenant', () => {
  const code = ref<string>(resolveTenantCode())
  const brand = ref<TenantBrand | null>(null)
  const loaded = ref(false)
  const error = ref<TenantLoadError | null>(null)

  async function loadBrand(): Promise<TenantBrand | null> {
    if (loaded.value) return brand.value
    if (!code.value) {
      error.value = 'NO_CODE'
      loaded.value = true
      return null
    }
    try {
      const res: any = await request({
        url: '/tenant/brand',
        method: 'get',
        headers: { isToken: false }
      })
      const data = (res?.data ?? res) as TenantBrand
      if (data && typeof data === 'object' && 'tenantCode' in data) {
        brand.value = data
        // 以服务端返回为准：自定义域名（如客户专属域名）下浏览器 hostname 解出的 code
        // 与真实 tenantCode 可能不一致，brand 接口的 tenantCode 是经 Nginx X-Tenant-Code 解析后的权威值
        if (data.tenantCode && data.tenantCode !== code.value) {
          code.value = data.tenantCode
        }
      } else {
        error.value = 'NOT_FOUND'
      }
    } catch (e: any) {
      const status = e?.response?.status
      error.value = status === 404 ? 'NOT_FOUND' : 'NETWORK'
    }
    loaded.value = true
    return brand.value
  }

  return { code, brand, loaded, error, loadBrand }
})
