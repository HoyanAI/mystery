import { defineStore } from 'pinia';
import { ref } from 'vue';
import { getCurrentTenantBrand } from '@/api/system/tenant';
import { TenantBrandVO } from '@/api/system/tenant/types';

/**
 * 当前登录租户品牌 store
 * <p>
 * 缓存当前租户的品牌信息（logo、品牌名、登录方式等），供侧边栏 Logo 等组件使用。
 * 登出时调用 clear() 重置，避免重登后残留旧租户品牌。
 */
export const useCurrentTenantBrandStore = defineStore('currentTenantBrand', () => {
  const brand = ref<TenantBrandVO | null>(null);
  const loaded = ref(false);

  const loadBrand = async (force = false) => {
    if (loaded.value && !force) return;
    try {
      const res = await getCurrentTenantBrand();
      brand.value = res.data || null;
      loaded.value = true;
    } catch {
      brand.value = null;
    }
  };

  const clear = () => {
    brand.value = null;
    loaded.value = false;
  };

  return { brand, loaded, loadBrand, clear };
});
