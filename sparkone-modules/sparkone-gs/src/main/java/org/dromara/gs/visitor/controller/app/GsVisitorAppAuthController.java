package org.dromara.gs.visitor.controller.app;

import cn.dev33.satoken.annotation.SaIgnore;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.utils.ServletUtils;
import org.dromara.common.encrypt.annotation.ApiEncrypt;
import org.dromara.common.ratelimiter.annotation.RateLimiter;
import org.dromara.common.ratelimiter.enums.LimitType;
import org.dromara.gs.visitor.domain.bo.GsVisitorRegisterBo;
import org.dromara.gs.visitor.domain.bo.GsVisitorSmsCodeBo;
import org.dromara.gs.visitor.service.GsVisitorSmsService;
import org.dromara.gs.visitor.service.IGsVisitorAuthService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 访问员端：短信验证码与注册（免登录）。登录走统一的 /auth/login，授权类型 visitor_password、visitor_sms
 *
 * @author jin
 */
@SaIgnore
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/auth")
public class GsVisitorAppAuthController {

    private final GsVisitorSmsService smsService;
    private final IGsVisitorAuthService authService;

    /**
     * 发送短信验证码。同一手机号 60 秒 1 次
     */
    @RateLimiter(key = "#bo.mobile", time = 60, count = 1)
    @PostMapping("/sms-code")
    public R<Void> smsCode(@Validated @RequestBody GsVisitorSmsCodeBo bo) {
        smsService.send(bo.getMobile(), bo.getScene(), ServletUtils.getClientIP());
        return R.ok();
    }

    /**
     * 注册
     */
    @ApiEncrypt
    @RateLimiter(time = 60, count = 10, limitType = LimitType.IP)
    @PostMapping("/register")
    public R<Void> register(@Validated @RequestBody GsVisitorRegisterBo bo) {
        authService.register(bo);
        return R.ok();
    }
}
