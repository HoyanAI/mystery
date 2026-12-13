import { beforeAll, describe, expect, it, vi } from 'vitest';
import * as Vue from 'vue';
import { createMemoryHistory, createRouter } from 'vue-router';

vi.mock('@/layout/index.vue', () => ({ default: {} }));
vi.mock('@/utils/tenant', () => ({ resolveTenantCode: () => 'root', loadTenantView: () => undefined }));
vi.mock('@/views/system/user/authRole.vue', () => ({ default: { template: '<div>QA roles</div>' } }));
beforeAll(() => vi.stubGlobal('defineComponent', Vue.defineComponent));

describe('user role assignment navigation', () => {
  it('registers the actual button target with the same edit permission and preserves user ID on deep refresh', async () => {
    const { dynamicRoutes } = await import('../index');
    const route = dynamicRoutes.find(r => r.path === '/system/user-auth');
    expect(route?.permissions).toEqual(['system:user:edit']);
    for (let load = 0; load < 2; load++) {
      const router = createRouter({ history: createMemoryHistory(), routes: [route!] });
      await router.push('/system/user-auth/role/2117856650793590785');
      expect(router.currentRoute.value.name).toBe('UserAuthRole');
      expect(router.currentRoute.value.params.userId).toBe('2117856650793590785');
    }
  });
});
