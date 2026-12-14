package org.dromara.gs.config.domain.bo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.dromara.gs.config.domain.vo.GsAuditStep;

import java.math.BigDecimal;
import java.util.List;

/**
 * 租户配置保存入参。审核步骤的结构校验见 GsAuditStepsValidator
 *
 * @author jin
 */
@Data
public class GsConfigBo {

    /** 审核步骤 */
    @NotEmpty(message = "审核步骤不能为空")
    @Valid
    private List<GsAuditStep> auditSteps;

    /** 小时提醒开关 */
    @NotNull(message = "小时提醒开关不能为空")
    private Boolean reminderHoursEnabled;

    /** 提醒小时数 */
    @NotNull(message = "提醒小时数不能为空")
    @Min(value = 1, message = "提醒小时数范围 1 到 720")
    @Max(value = 720, message = "提醒小时数范围 1 到 720")
    private Integer reminderHours;

    /** 天数提醒开关 */
    @NotNull(message = "天数提醒开关不能为空")
    private Boolean reminderDaysEnabled;

    /** 提醒天数 */
    @NotNull(message = "提醒天数不能为空")
    @Min(value = 1, message = "提醒天数范围 1 到 90")
    @Max(value = 90, message = "提醒天数范围 1 到 90")
    private Integer reminderDays;

    /** QC 抽检比例（百分比） */
    @NotNull(message = "抽检比例不能为空")
    @Min(value = 0, message = "抽检比例范围 0 到 100")
    @Max(value = 100, message = "抽检比例范围 0 到 100")
    private Integer qcSampleRate;

    /** 调价审批比例（百分比） */
    @NotNull(message = "调价审批比例不能为空")
    @DecimalMin(value = "0", message = "调价审批比例范围 0 到 1000")
    @DecimalMax(value = "1000", message = "调价审批比例范围 0 到 1000")
    private BigDecimal priceApprovalRatio;

    /** 重复限制月数 */
    @NotNull(message = "重复限制月数不能为空")
    @Min(value = 0, message = "重复限制月数范围 0 到 120")
    @Max(value = 120, message = "重复限制月数范围 0 到 120")
    private Integer repeatLimitMonths;

    /** 申诉窗口天数 */
    @NotNull(message = "申诉窗口天数不能为空")
    @Min(value = 0, message = "申诉窗口天数范围 0 到 365")
    @Max(value = 365, message = "申诉窗口天数范围 0 到 365")
    private Integer appealWindowDays;

    /** 邀请有效小时数，不传则保持原值（新建时默认 48） */
    @Min(value = 1, message = "邀请有效小时数范围 1 到 720")
    @Max(value = 720, message = "邀请有效小时数范围 1 到 720")
    private Integer invitationExpireHours;

    /** 合格线（0 到 100），不传则保持原值（新建时默认 80） */
    @DecimalMin(value = "0", message = "合格线范围 0 到 100")
    @DecimalMax(value = "100", message = "合格线范围 0 到 100")
    @Digits(integer = 3, fraction = 2, message = "合格线最多 2 位小数")
    private BigDecimal passLine;
}
