package org.dromara.gs.visitor.controller.app;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.vo.GsVisitorProfileVo;
import org.dromara.gs.visitor.service.IGsVisitorAuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 访问员端：本人信息
 *
 * @author jin
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/profile")
public class GsVisitorAppProfileController {

    private final IGsVisitorAuthService authService;

    /**
     * 当前访问员的个人信息
     */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping
    public R<GsVisitorProfileVo> profile() {
        return R.ok(authService.getProfile(VisitorScope.requireVisitorId()));
    }
}
