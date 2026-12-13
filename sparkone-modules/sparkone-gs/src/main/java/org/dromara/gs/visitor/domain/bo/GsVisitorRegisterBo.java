package org.dromara.gs.visitor.domain.bo;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.dromara.common.core.xss.Xss;

/**
 * 访问员注册
 *
 * @author jin
 */
@Data
public class GsVisitorRegisterBo {

    /** 手机号 */
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = GsVisitorLoginBo.MOBILE_REGEX, message = "手机号格式不正确")
    private String mobile;

    /** 短信验证码 */
    @NotBlank(message = "短信验证码不能为空")
    private String smsCode;

    /** 密码 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 20, message = "密码长度必须介于 6 和 20 之间")
    private String password;

    /** 邮箱，用于接收任务邀请和提醒 */
    @NotBlank(message = "邮箱不能为空")
    @Email(message = "邮箱格式不正确")
    @Size(max = 100, message = "邮箱长度不能超过 100 个字符")
    private String email;

    /** 昵称，选填 */
    @Xss(message = "昵称不能包含脚本字符")
    @Size(max = 50, message = "昵称长度不能超过 50 个字符")
    private String nickName;
}
