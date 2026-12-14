package org.dromara.gs.review.domain.bo;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 通过、放行：带当前步骤，防止重复点击
 *
 * @author jin
 */
@Data
public class GsStepBo {

    @NotBlank(message = "步骤不能为空")
    private String step;
}
