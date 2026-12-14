package org.dromara.gs.appeal.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 员工直接关闭
 *
 * @author jin
 */
@Data
public class GsAppealCloseBo {

    @NotBlank(message = "关闭原因不能为空")
    @Size(max = 500, message = "关闭原因不能超过 500 个字符")
    private String reason;
}
