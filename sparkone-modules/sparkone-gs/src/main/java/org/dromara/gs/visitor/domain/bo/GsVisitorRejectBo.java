package org.dromara.gs.visitor.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 驳回认证、解除黑名单等需要填写原因的操作
 *
 * @author jin
 */
@Data
public class GsVisitorRejectBo {

    /** 原因 */
    @NotBlank(message = "原因不能为空")
    @Size(max = 500, message = "原因长度不能超过{max}个字符")
    private String reason;
}
