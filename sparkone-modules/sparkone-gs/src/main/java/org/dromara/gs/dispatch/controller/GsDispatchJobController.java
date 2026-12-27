package org.dromara.gs.dispatch.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.dispatch.domain.vo.GsJobResultVo;
import org.dromara.gs.attachment.service.GsRetentionCleanupService;
import org.dromara.gs.attachment.service.GsUploadCleanupService;
import org.dromara.gs.invitation.service.GsInvitationExpireService;
import org.dromara.gs.invitation.service.GsReminderService;
import org.dromara.gs.dictation.service.GsDictationService;
import org.dromara.gs.appeal.service.GsAppealAutoCloseService;
import org.dromara.gs.job.GsAiRetryJob;
import org.dromara.gs.job.GsAppealAutoCloseJob;
import org.dromara.gs.job.GsDictationRetryJob;
import org.dromara.gs.review.ai.GsAiDispatchService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 手工触发邀请过期、任务提醒、上传清理、AI 判定重试与口述转写重试，仅开发环境注册（生产 profile 没有这个接口），便于接口测试。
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
    private final GsUploadCleanupService uploadCleanupService;
    private final GsAiDispatchService aiDispatchService;
    private final GsDictationService dictationService;
    private final GsAppealAutoCloseService appealAutoCloseService;
    private final GsRetentionCleanupService retentionCleanupService;

    /**
     * 立即执行一次邀请过期与任务提醒
     */
    @SaCheckPermission("gs:dispatch:job")
    @PostMapping("/run")
    public R<GsJobResultVo> run(@RequestParam(required = false) Integer uploadHours,
                                @RequestParam(required = false) Integer aiMinutes,
                                @RequestParam(required = false) Integer dictationMinutes,
                                @RequestParam(required = false) Integer appealDays,
                                @RequestParam(required = false) Integer retentionDays) {
        GsJobResultVo vo = new GsJobResultVo();
        vo.setExpired(expireService.expireDue());
        vo.setReminded(reminderService.remindDue() + reminderService.remindExamDue());
        // uploadHours 仅开发环境用于测试清理：超过多少小时仍在上传的附件算超时，默认 72
        vo.setUploadsCleared(uploadCleanupService.clearStale(uploadHours == null
            ? GsUploadCleanupService.STALE_AFTER : java.time.Duration.ofHours(Math.max(0, uploadHours))));
        // aiMinutes 仅开发环境用于测试重试：pending 超过多少分钟算长时间未判定，默认 10
        vo.setAiRetried(aiDispatchService.retryStale(aiMinutes == null
            ? GsAiRetryJob.STALE_AFTER : java.time.Duration.ofMinutes(Math.max(0, aiMinutes))));
        // dictationMinutes 仅开发环境用于测试重试：transcribing 超过多少分钟算长时间未处理，默认 10
        vo.setDictationRetried(dictationService.retryStale(dictationMinutes == null
            ? GsDictationRetryJob.STALE_AFTER : java.time.Duration.ofMinutes(Math.max(0, dictationMinutes))));
        // appealDays 仅开发环境用于测试自动结案：裁定超过多少天仍未确认算超时，默认 7
        vo.setAppealsClosed(appealAutoCloseService.closeStale(appealDays == null
            ? GsAppealAutoCloseJob.STALE_DAYS : Math.max(0, appealDays)));
        // retentionDays 仅开发环境用于测试附件清理：放行或取消满多少天算超过保存期限，默认按 gs.attachment.retention-months
        vo.setAttachmentsCleared(retentionDays == null ? retentionCleanupService.clearExpired()
            : retentionCleanupService.clearExpiredByDays(retentionDays));
        return R.ok(vo);
    }
}
