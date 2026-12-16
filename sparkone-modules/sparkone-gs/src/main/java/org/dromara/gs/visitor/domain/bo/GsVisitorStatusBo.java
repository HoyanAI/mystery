package org.dromara.gs.visitor.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 停用、启用访问员
 *
 * @author jin
 */
@Data
public class GsVisitorStatusBo {

    /** 目标状态：0 正常，1 停用 */
    @NotBlank(message = "状态不能为空")
    @Pattern(regexp = "[01]", message = "状态只能是 0 或 1")
    private String status;

    /** 操作人确认收回待补正任务。 */
    private boolean confirmReturnedTasks;
}
