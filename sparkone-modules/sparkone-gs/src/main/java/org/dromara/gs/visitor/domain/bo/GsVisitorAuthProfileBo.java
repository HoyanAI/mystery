package org.dromara.gs.visitor.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.dromara.common.core.xss.Xss;

/**
 * 访问员提交认证资料
 *
 * @author jin
 */
@Data
public class GsVisitorAuthProfileBo {

    /** 真实姓名 */
    @NotBlank(message = "姓名不能为空")
    @Size(max = 50, message = "姓名长度不能超过{max}个字符")
    @Xss(message = "姓名不能包含脚本字符")
    private String realName;

    /** 身份证号（18 位） */
    @NotBlank(message = "身份证号不能为空")
    @Size(max = 30, message = "身份证号长度不正确")
    private String idCard;

    /** 常驻城市 */
    @NotBlank(message = "城市不能为空")
    @Size(max = 50, message = "城市长度不能超过{max}个字符")
    @Xss(message = "城市不能包含脚本字符")
    private String city;

    /** 是否接受承诺书，必须为 true */
    private Boolean commitmentAccepted;
}
