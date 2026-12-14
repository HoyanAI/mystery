import { useDynamicTenantStore } from '@/store/modules/dynamicTenant';
import { useUserStore } from '@/store/modules/user';

/** 默认（平台）租户编号 */
export const DEFAULT_TENANT_ID = '000000';

/** 提示文案：门店和客户账号属于品牌租户 */
export const BRAND_TENANT_TIP = '门店和客户账号属于品牌租户，请先在左下角切换到品牌租户';

/**
 * 当前生效租户是否为默认租户：没有切换到其他租户，且登录租户就是默认租户。
 * 为真时门店、客户账号页面只提示，不发查询请求。
 */
export const isDefaultTenant = (): boolean => !useDynamicTenantStore().tenantId && useUserStore().tenantId === DEFAULT_TENANT_ID;

/** 提示文案：项目和问卷属于品牌租户 */
export const BRAND_TENANT_TIP_QUESTIONNAIRE = '项目和问卷属于品牌租户，请先在左下角切换到品牌租户';

/** 提示文案：轮次、任务和执行配置属于品牌租户 */
export const BRAND_TENANT_TIP_ROUND = '轮次、单店任务和执行配置属于品牌租户，请先在左下角切换到品牌租户';

/** 提示文案：门店报告与汇总属于品牌租户 */
export const BRAND_TENANT_TIP_REPORT = '报告数据属于品牌租户，请先在左下角切换到品牌租户';
