import { describe, it, expect, vi, beforeEach } from 'vitest';

/**
 * 租户切换器的显示条件，与后端 TenantResolveFilter.canSwitchTenant 一致。
 * 用户状态模块依赖自动导入的全局函数，这里替换成只含所需字段的假对象。
 */
const user = { userId: '' as string | number, tenantId: '', permissions: [] as string[], roles: [] as string[] };
vi.mock('@/store/modules/user', () => ({ useUserStore: () => user }));

const { canSwitchTenant, TENANT_SWITCH_PERMISSION } = await import('../permission');

describe('canSwitchTenant', () => {
  const setUser = (userId: string, tenantId: string, permissions: string[]) => {
    user.userId = userId;
    user.tenantId = tenantId;
    user.permissions = permissions;
  };

  beforeEach(() => setUser('', '', []));

  it('超管可以切换', () => {
    setUser('1', '000000', ['*:*:*']);
    expect(canSwitchTenant()).toBe(true);
  });

  it('默认租户下持有切换权限的员工可以切换', () => {
    setUser('100', '000000', [TENANT_SWITCH_PERMISSION, 'system:user:list']);
    expect(canSwitchTenant()).toBe(true);
  });

  it('没有切换权限的员工不能切换', () => {
    setUser('100', '000000', ['system:user:list']);
    expect(canSwitchTenant()).toBe(false);
  });

  it('品牌租户里的客户账号即使有该权限码也不能切换', () => {
    setUser('200', '255200', [TENANT_SWITCH_PERMISSION]);
    expect(canSwitchTenant()).toBe(false);
  });
});
