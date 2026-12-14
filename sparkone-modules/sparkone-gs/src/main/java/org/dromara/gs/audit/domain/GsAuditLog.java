package org.dromara.gs.audit.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 审计日志。租户级，只增不改
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_audit_log")
public class GsAuditLog extends TenantEntity {

    /** 日志编号 */
    @TableId(value = "log_id")
    private Long logId;

    /** 业务类型：round、task、price 等 */
    private String bizType;

    /** 业务编号 */
    private Long bizId;

    /** 动作 */
    private String action;

    /** 变更前（jsonb，JSON 文本） */
    private String beforeValue;

    /** 变更后（jsonb，JSON 文本） */
    private String afterValue;

    /** 原因 */
    private String reason;

    /** 操作人，系统触发时为空 */
    private Long operator;

    /** 操作时间 */
    private Date operTime;
}
