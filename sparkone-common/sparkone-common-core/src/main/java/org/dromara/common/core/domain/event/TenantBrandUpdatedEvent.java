package org.dromara.common.core.domain.event;

/**
 * 租户品牌信息变更事件
 * <p>
 * 由 SysTenantService 在更新租户成功后发布，订阅方据此清理品牌缓存。
 *
 * @param tenantCode 租户短代码
 * @author SparkOne
 */
public record TenantBrandUpdatedEvent(String tenantCode) {
}
