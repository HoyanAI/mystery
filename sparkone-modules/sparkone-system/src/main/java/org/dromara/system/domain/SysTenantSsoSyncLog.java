package org.dromara.system.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.io.Serial;

/**
 * 租户 SSO 同步日志对象 sys_tenant_sso_sync_log
 *
 * <p>只读日志表，不提供业务 Bo（不经由 API body 创建）。</p>
 *
 * @author SparkOne
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_tenant_sso_sync_log")
public class SysTenantSsoSyncLog extends TenantEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键（DB BIGSERIAL 自增）
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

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

}
