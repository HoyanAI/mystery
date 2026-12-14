package org.dromara.gs.dispatch.domain.bo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 手工标记准入通过
 *
 * @author jin
 */
@Data
public class GsAdmissionBo {

    /** 轮次编号 */
    @NotNull(message = "轮次编号不能为空")
    private Long roundId;

    /** 访问员编号 */
    @NotNull(message = "访问员编号不能为空")
    private Long visitorId;
}
