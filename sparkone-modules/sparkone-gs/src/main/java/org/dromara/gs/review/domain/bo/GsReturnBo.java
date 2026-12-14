package org.dromara.gs.review.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 退回：当前步骤、去向（visitor 或步骤标识）、原因
 *
 * @author jin
 */
@Data
public class GsReturnBo {

    @NotBlank(message = "步骤不能为空")
    private String step;

    @NotBlank(message = "退回去向不能为空")
    private String target;

    @NotBlank(message = "退回原因不能为空")
    @Size(max = 500, message = "退回原因不能超过 500 个字符")
    private String reason;
}
