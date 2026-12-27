package org.dromara.gs.mail.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.system.domain.SysTenant;
import org.dromara.system.mapper.SysTenantMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Date;

/**
 * 业务通知邮件：组装内容并在当前事务提交后发送。调用方须已在正确的租户上下文里（品牌名称取当前租户）。
 * 访问员没有邮箱时记一条失败记录，不抛错
 *
 * @author jin
 */
@Service
public class GsNotifyService {

    public static final String BIZ_INVITATION = "invitation";
    public static final String BIZ_TASK = "task";
    public static final String BIZ_REMINDER = "reminder";
    public static final String BIZ_APPEAL = "appeal";

    private final GsMailService mailService;
    private final SysTenantMapper tenantMapper;
    private final GsRoundMapper roundMapper;
    private final URI visitorOrigin;

    public GsNotifyService(GsMailService mailService, SysTenantMapper tenantMapper, GsRoundMapper roundMapper,
                           @Value("${gs.visitor.public-origin:}") String visitorPublicOrigin) {
        this.mailService = mailService;
        this.tenantMapper = tenantMapper;
        this.roundMapper = roundMapper;
        this.visitorOrigin = parseVisitorOrigin(visitorPublicOrigin);
    }

    /** 邀请邮件 */
    public void invitation(GsVisitor visitor, GsTask task, GsRound round, Long invitationId, Date expireTime) {
        GsMailTemplates.Info info = info(task, round);
        String invitationUrl = visitorOrigin == null ? null : visitorOrigin.resolve("/#/invitations/" + invitationId).toASCIIString();
        deliver(visitor, GsMailTemplates.invitationSubject(info), GsMailTemplates.invitationBody(info, expireTime, invitationUrl),
            BIZ_INVITATION, invitationId);
    }

    /** 未选中通知 */
    public void unselected(GsVisitor visitor, GsTask task, GsRound round, Long invitationId) {
        GsMailTemplates.Info info = info(task, round);
        deliver(visitor, GsMailTemplates.unselectedSubject(info), GsMailTemplates.unselectedBody(info),
            BIZ_INVITATION, invitationId);
    }

    /** 任务取消通知承接人 */
    public void taskCancelled(GsVisitor visitor, GsTask task, String reason) {
        GsMailTemplates.Info info = info(task, null);
        deliver(visitor, GsMailTemplates.cancelSubject(info), GsMailTemplates.cancelBody(info, reason), BIZ_TASK, task.getTaskId());
    }

    /** 任务撤回通知原承接人 */
    public void taskWithdrawn(GsVisitor visitor, GsTask task, String reason) {
        GsMailTemplates.Info info = info(task, null);
        deliver(visitor, GsMailTemplates.withdrawSubject(info), GsMailTemplates.withdrawBody(info, reason), BIZ_TASK, task.getTaskId());
    }

    /** 审核退回访问员补正通知 */
    public void taskReturned(GsVisitor visitor, GsTask task, String reason) {
        GsMailTemplates.Info info = info(task, null);
        deliver(visitor, GsMailTemplates.returnSubject(info), GsMailTemplates.returnBody(info, reason), BIZ_TASK, task.getTaskId());
    }

    /** 提醒 */
    public void reminder(GsVisitor visitor, GsTask task, GsRound round, String kind, int amount) {
        GsMailTemplates.Info info = info(task, round);
        deliver(visitor, GsMailTemplates.reminderSubject(info), GsMailTemplates.reminderBody(info, kind, amount),
            BIZ_REMINDER, task.getTaskId());
    }

    /** 待考试提醒 */
    public void examReminder(GsVisitor visitor, GsTask task, GsRound round, String kind, int amount) {
        GsMailTemplates.Info info = info(task, round);
        String url = visitorOrigin == null ? null : visitorOrigin.resolve("/#/exams/" + round.getRoundId()).toASCIIString();
        deliver(visitor, GsMailTemplates.examReminderSubject(info), GsMailTemplates.examReminderBody(info, kind, amount, url),
            BIZ_REMINDER, task.getTaskId());
    }

    /**
     * 申诉裁定结果通知发起人（驳回或改分）。收件地址由调用方从账号取，为空时只记一条失败记录
     */
    public void appealDecided(String email, GsTask task, Long appealId, boolean adjusted, String note,
                              BigDecimal newTotal, Integer newVersionNo) {
        GsMailTemplates.Info info = info(task, null);
        String subject = adjusted ? GsMailTemplates.appealAdjustedSubject(info) : GsMailTemplates.appealRejectedSubject(info);
        String body = adjusted ? GsMailTemplates.appealAdjustedBody(info, note, newTotal, newVersionNo)
            : GsMailTemplates.appealRejectedBody(info, note);
        if (StringUtils.isBlank(email)) {
            mailService.recordMissingAddress(subject, body, BIZ_APPEAL, appealId, "发起人未填写邮箱");
            return;
        }
        mailService.sendAfterCommit(email, subject, body, BIZ_APPEAL, appealId);
    }

    private void deliver(GsVisitor visitor, String subject, String body, String bizType, Long bizId) {
        if (visitor == null || StringUtils.isBlank(visitor.getEmail())) {
            mailService.recordMissingAddress(subject, body, bizType, bizId, "访问员未填写邮箱");
            return;
        }
        mailService.sendAfterCommit(visitor.getEmail(), subject, body, bizType, bizId);
    }

    private GsMailTemplates.Info info(GsTask task, GsRound round) {
        GsRound r = round;
        if (r == null && task.getRoundId() != null) {
            r = roundMapper.selectById(task.getRoundId());
        }
        return new GsMailTemplates.Info(brandName(), task.getStoreName(), task.getAddress(), task.getFinalPrice(),
            r == null ? null : r.getRoundName(), r == null ? null : r.getStartDate(), r == null ? null : r.getEndDate());
    }

    private String brandName() {
        String tenantId = TenantHelper.getTenantId();
        if (StringUtils.isBlank(tenantId)) {
            return "";
        }
        SysTenant tenant = tenantMapper.selectOne(new LambdaQueryWrapper<SysTenant>().eq(SysTenant::getTenantId, tenantId), false);
        return tenant == null || tenant.getCompanyName() == null ? tenantId : tenant.getCompanyName();
    }

    private static URI parseVisitorOrigin(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String message = "GS_VISITOR_PUBLIC_ORIGIN 必须是访问员端的 HTTP 或 HTTPS 源地址";
        URI origin;
        try {
            origin = URI.create(value.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(message);
        }
        boolean http = "http".equalsIgnoreCase(origin.getScheme()) || "https".equalsIgnoreCase(origin.getScheme());
        if (!http || origin.getHost() == null || origin.getRawUserInfo() != null
            || origin.getRawQuery() != null || origin.getRawFragment() != null
            || (!origin.getRawPath().isEmpty() && !"/".equals(origin.getRawPath()))) {
            throw new IllegalArgumentException(message);
        }
        return origin;
    }
}
