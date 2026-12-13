import { useUserStore } from '@/store/modules/user';

/**
 * 字符权限校验
 * @param {Array} value 校验值
 * @returns {Boolean}
 */
export const checkPermi = (value: any) => {
  if (value && value instanceof Array && value.length > 0) {
    const permissions = useUserStore().permissions;
    const permissionDatas = value;
    const all_permission = '*:*:*';

    const hasPermission = permissions.some((permission) => {
      return all_permission === permission || permissionDatas.includes(permission);
    });

    if (!hasPermission) {
      return false;
    }
    return true;
  } else {
    console.error(`need roles! Like checkPermi="['system:user:add','system:user:edit']"`);
    return false;
  }
};

/**
 * 角色权限校验
 * @param {Array} value 校验值
 * @returns {Boolean}
 */
export const checkRole = (value: any): boolean => {
  if (value && value instanceof Array && value.length > 0) {
    const roles = useUserStore().roles;
    const permissionRoles = value;
    const super_admin = 'admin';

    const hasRole = roles.some((role) => {
      return super_admin === role || permissionRoles.includes(role);
    });

    if (!hasRole) {
      return false;
    }
    return true;
  } else {
    console.error(`need roles! Like checkRole="['admin','editor']"`);
    return false;
  }
};

/** 切换租户视角的权限码，与后端 TenantConstants.TENANT_SWITCH_PERMISSION 一致 */
export const TENANT_SWITCH_PERMISSION = 'system:tenant:switch';
/** 默认租户编号，内部员工都在这个租户 */
const DEFAULT_TENANT_ID = '000000';

/**
 * 当前用户能否切换租户视角：超管，或登录在默认租户且持有切换权限的内部员工。
 * 客户账号登录在品牌租户，不能切换。规则与后端 TenantResolveFilter.canSwitchTenant 一致
 */
export const canSwitchTenant = (): boolean => {
  const userStore = useUserStore();
  if (Number(userStore.userId) === 1) {
    return true;
  }
  return userStore.tenantId === DEFAULT_TENANT_ID && checkPermi([TENANT_SWITCH_PERMISSION]);
};
