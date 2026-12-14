package org.dromara.gs.settlement.domain.bo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 新增手工补偿
 *
 * @author jin
 */
@Data
public class GsCompensationBo {

    @NotNull(message = "任务不能为空")
    private Long taskId;

    @NotNull(message = "访问员不能为空")
    private Long visitorId;

    /** 金额：大于 0、不超过 10000、最多 2 位小数 */
    @NotNull(message = "补偿金额不能为空")
    private BigDecimal amount;

    /** 原因：必填，不超过 200 字 */
    private String reason;
}
