package org.dromara.gs.dispatch.domain.bo;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 发送邀请
 *
 * @author jin
 */
@Data
public class GsInviteBo {

    /** 任务编号 */
    @NotNull(message = "任务编号不能为空")
    private Long taskId;

    /** 访问员编号列表，一次最多 50 人 */
    @NotEmpty(message = "请选择访问员")
    @Size(max = 50, message = "一次最多邀请{max}人")
    private List<Long> visitorIds;
}
