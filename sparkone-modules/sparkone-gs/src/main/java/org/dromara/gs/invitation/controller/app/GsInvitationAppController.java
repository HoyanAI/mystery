package org.dromara.gs.invitation.controller.app;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.gs.invitation.domain.vo.GsInvitationAppVo;
import org.dromara.gs.invitation.service.IGsInvitationAppService;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 访问员端：我的邀请
 *
 * @author jin
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/invitations")
public class GsInvitationAppController {

    private final IGsInvitationAppService invitationService;

    /**
     * 本人的邀请（跨租户），可按状态筛选
     *
     * @param status 状态，可空
     */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping
    public R<List<GsInvitationAppVo>> list(@RequestParam(required = false) String status) {
        return R.ok(invitationService.list(status));
    }

    /**
     * 接受邀请
     *
     * @param invitationId 邀请编号
     */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/{invitationId}/accept")
    public R<Void> accept(@PathVariable Long invitationId) {
        invitationService.accept(invitationId);
        return R.ok();
    }

    /**
     * 拒绝邀请
     *
     * @param invitationId 邀请编号
     */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/{invitationId}/reject")
    public R<Void> reject(@PathVariable Long invitationId) {
        invitationService.reject(invitationId);
        return R.ok();
    }
}
