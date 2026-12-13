package org.dromara.system.domain.vo;

import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import org.dromara.system.domain.SysTenantSsoSyncLog;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

/**
 * 租户 SSO 同步日志视图对象 sys_tenant_sso_sync_log
 *
 * @author SparkOne
 */
@Data
@AutoMapper(target = SysTenantSsoSyncLog.class)
public class SysTenantSsoSyncLogVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    private Long id;

    /**
     * 租户编号
     */
    private String tenantId;

    /**
     * 平台
     */
    private String platform;

    /**
     * 触发类型 AUTO（定时）/ MANUAL（手动）
     */
    private String triggerType;

    /**
     * 状态 SUCCESS / PARTIAL / FAILED
     */
    private String status;

    /**
     * 总数
     */
    private Integer totalCount;

    /**
     * 新建数
     */
    private Integer createdCount;

    /**
     * 更新数
     */
    private Integer updatedCount;

    /**
     * 失败数
     */
    private Integer failedCount;

    /**
     * 错误信息
     */
    private String errorMessage;

    /**
     * 耗时毫秒
     */
    private Long costMs;

    /**
     * 创建时间
     */
    private Date createTime;

}
