package org.dromara.system.service;

import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.system.domain.vo.SysTenantSsoSyncLogVo;

/**
 * 租户 SSO 同步日志查询服务（只读）。
 *
 * @author SparkOne
 */
public interface ITenantSsoSyncLogService {

    /**
     * 按租户 + 可选平台分页查询同步日志。
     */
    TableDataInfo<SysTenantSsoSyncLogVo> page(String tenantId, String platform, PageQuery pageQuery);
}
