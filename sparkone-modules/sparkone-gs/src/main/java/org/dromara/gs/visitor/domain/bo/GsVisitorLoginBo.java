package org.dromara.gs.visitor.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 访问员登录请求体（授权类型 visitor_password 用 password，visitor_sms 用 smsCode）
 *
 * @author jin
 */
@Data
public class GsVisitorLoginBo {

    /** 中国大陆手机号 */
    public static final String MOBILE_REGEX = "^1\\d{10}$";

    /** 手机号 */
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = MOBILE_REGEX, message = "手机号格式不正确")
    private String mobile;

    /** 密码 */
    private String password;

    /** 短信验证码 */
    private String smsCode;
}
