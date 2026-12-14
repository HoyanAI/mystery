package org.dromara.gs.task.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 取消、撤回的原因
 *
 * @author jin
 */
@Data
public class GsReasonBo {

    /** 原因 */
    @NotBlank(message = "原因不能为空")
    @Size(max = 500, message = "原因长度不能超过{max}个字符")
    private String reason;
}
