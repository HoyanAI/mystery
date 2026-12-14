package org.dromara.gs.config.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.math.BigDecimal;

/**
 * 租户配置。租户级，每个租户一行
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_tenant_config")
public class GsTenantConfig extends TenantEntity {

    /** 配置编号 */
    @TableId(value = "config_id")
    private Long configId;

    /** 审核步骤（jsonb，JSON 文本） */
    private String auditSteps;

    /** 小时提醒开关 */
    private Boolean reminderHoursEnabled;

    /** 提醒小时数 */
    private Integer reminderHours;

    /** 天数提醒开关 */
    private Boolean reminderDaysEnabled;

    /** 提醒天数 */
    private Integer reminderDays;

    /** QC 抽检比例（百分比） */
    private Integer qcSampleRate;

    /** 调价审批比例（百分比） */
    private BigDecimal priceApprovalRatio;

    /** 重复限制月数 */
    private Integer repeatLimitMonths;

    /** 申诉窗口天数 */
    private Integer appealWindowDays;

    /** 邀请有效小时数 */
    private Integer invitationExpireHours;

    /** 合格线（0 到 100） */
    private BigDecimal passLine;
}
