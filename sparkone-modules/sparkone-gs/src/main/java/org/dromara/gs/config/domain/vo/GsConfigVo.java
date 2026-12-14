package org.dromara.gs.config.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 租户配置返回对象，同时也是发布轮次时写入快照的内容
 *
 * @author jin
 */
@Data
public class GsConfigVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 审核步骤 */
    private List<GsAuditStep> auditSteps = new ArrayList<>();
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
    private Integer invitationExpireHours = 48;
    /** 合格线（0 到 100） */
    private BigDecimal passLine = new BigDecimal("80");
}
