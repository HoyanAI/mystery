package org.dromara.gs.dispatch.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.dispatch.domain.vo.GsJobResultVo;
import org.dromara.gs.invitation.service.GsInvitationExpireService;
import org.dromara.gs.invitation.service.GsReminderService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 手工触发邀请过期与任务提醒，仅开发环境注册（生产 profile 没有这个接口），便于接口测试。
 * 与定时任务共用同一套服务，不经过分布式锁，处理所有租户
 *
 * @author jin
 */
@Profile("dev")
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/dispatch/jobs")
public class GsDispatchJobController extends BaseController {

    private final GsInvitationExpireService expireService;
    private final GsReminderService reminderService;

    /**
     * 立即执行一次邀请过期与任务提醒
     */
    @SaCheckPermission("gs:dispatch:job")
    @PostMapping("/run")
    public R<GsJobResultVo> run() {
        GsJobResultVo vo = new GsJobResultVo();
        vo.setExpired(expireService.expireDue());
        vo.setReminded(reminderService.remindDue());
        return R.ok(vo);
    }
}
