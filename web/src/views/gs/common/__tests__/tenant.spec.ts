import { describe, it, expect, vi, beforeEach } from 'vitest';

const dynamic = { tenantId: '' };
const user = { tenantId: '' };
vi.mock('@/store/modules/dynamicTenant', () => ({ useDynamicTenantStore: () => dynamic }));
vi.mock('@/store/modules/user', () => ({ useUserStore: () => user }));

const { isDefaultTenant } = await import('../tenant');

describe('isDefaultTenant', () => {
  beforeEach(() => {
    dynamic.tenantId = '';
    user.tenantId = '';
  });

  it('登录默认租户且未切换时为真', () => {
    user.tenantId = '000000';
    expect(isDefaultTenant()).toBe(true);
  });

  it('已切换到品牌租户时为假', () => {
    user.tenantId = '000000';
    dynamic.tenantId = '255200';
    expect(isDefaultTenant()).toBe(false);
  });

  it('登录租户是品牌租户时为假', () => {
    user.tenantId = '255200';
    expect(isDefaultTenant()).toBe(false);
  });

  it('登录租户未知时为假', () => {
    expect(isDefaultTenant()).toBe(false);
  });
});
