import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { useDynamicTenantStore } from '@/store/modules/dynamicTenant';
import { globalHeaders } from '../request';

vi.mock('@/utils/auth', () => ({
  getToken: () => 'test-token',
  removeToken: vi.fn()
}));
vi.mock('@/lang', () => ({ getLanguage: () => 'zh_CN' }));
vi.mock('@/router', () => ({ default: { replace: vi.fn(), currentRoute: { value: { fullPath: '/' } } } }));

describe('globalHeaders', () => {
  beforeEach(() => {
    localStorage.clear();
    setActivePinia(createPinia());
  });

  it('includes the active dynamic tenant for direct upload requests', () => {
    useDynamicTenantStore().setTenant('200001');

    expect(globalHeaders()).toMatchObject({
      'X-Tenant-Dynamic': '200001'
    });
  });
});
