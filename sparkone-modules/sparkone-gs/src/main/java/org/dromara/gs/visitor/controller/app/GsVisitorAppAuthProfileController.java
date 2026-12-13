package org.dromara.gs.visitor.controller.app;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.encrypt.annotation.ApiEncrypt;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.bo.GsVisitorAuthProfileBo;
import org.dromara.gs.visitor.service.IGsVisitorAuthService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 访问员端：提交认证资料
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/auth-profile")
public class GsVisitorAppAuthProfileController {

    private final IGsVisitorAuthService authService;

    /**
     * 提交认证资料（含身份证号，请求体加密），只允许已注册或已驳回时提交
     */
    @ApiEncrypt
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping
    public R<Void> submit(@Validated @RequestBody GsVisitorAuthProfileBo bo) {
        authService.submitAuthProfile(VisitorScope.requireVisitorId(), bo);
        return R.ok();
    }
}
