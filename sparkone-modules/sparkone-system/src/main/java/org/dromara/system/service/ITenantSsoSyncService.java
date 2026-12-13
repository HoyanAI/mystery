package org.dromara.system.service;

import org.dromara.system.domain.SysTenantSsoSyncLog;

/**
 * 租户 SSO 通讯录同步服务。
 *
 * @author SparkOne
 */
public interface ITenantSsoSyncService {

    /**
     * 执行一次同步（部门 + 用户）。
     *
     * @param tenantId    租户 ID
     * @param platform    平台（dingtalk / wecom / feishu）
     * @param triggerType 触发类型（AUTO / MANUAL）
     * @return 持久化后的日志条目
     */
    SysTenantSsoSyncLog sync(String tenantId, String platform, String triggerType);
}
