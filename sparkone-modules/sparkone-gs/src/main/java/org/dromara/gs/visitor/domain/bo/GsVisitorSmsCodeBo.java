package org.dromara.gs.visitor.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 发送访问员短信验证码
 *
 * @author jin
 */
@Data
public class GsVisitorSmsCodeBo {

    /** 手机号 */
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = GsVisitorLoginBo.MOBILE_REGEX, message = "手机号格式不正确")
    private String mobile;

    /** 场景：login 登录，register 注册 */
    @NotBlank(message = "场景不能为空")
    @Pattern(regexp = "^(login|register)$", message = "场景只能是 login 或 register")
    private String scene;
}
