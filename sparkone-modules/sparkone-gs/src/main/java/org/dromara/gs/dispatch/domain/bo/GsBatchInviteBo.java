package org.dromara.gs.dispatch.domain.bo;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 在同一轮次内，向一名访问员发送多家门店的邀请。 */
@Data
public class GsBatchInviteBo {

    /** 当前派店轮次 */
    @NotNull(message = "轮次编号不能为空")
    private Long roundId;

    /** 勾选门店对应的单店任务 */
    @NotEmpty(message = "请选择门店")
    @Size(max = 100, message = "一次最多选择{max}家门店")
    private List<@NotNull(message = "任务编号不能为空") Long> taskIds;

    /** 唯一受邀人 */
    @NotNull(message = "请选择访问员")
    private Long visitorId;
}
