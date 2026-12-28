package org.dromara.gs.task.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.attachment.service.GsUploadCleanupService;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.invitation.service.GsInvitationService;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsPriceAdjust;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsPriceAdjustMapper;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 单店任务状态变更的唯一入口：状态机检查，带当前状态的条件更新，写审计日志。
 * 不检查租户守卫，调用方负责先进入正确的租户上下文（后台接口已有守卫，事件监听按租户切换）。
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsTaskTransitionService {

    public static final String STALE = "状态已变化，请刷新";

    private final GsTaskMapper taskMapper;
    private final GsPriceAdjustMapper priceAdjustMapper;
    private final GsAuditLogService auditLogService;
    private final GsInvitationService invitationService;
    private final GsNotifyService notifyService;
    private final GsVisitorMapper visitorMapper;
    private final GsUploadCleanupService uploadCleanupService;
    private final GsAdmissionMapper admissionMapper;

    /**
     * 撤回：gated、ready、doing 回到待分配，承接人清空（原访问员的草稿留存）。
     * 同时解除该访问员在此任务上的已选中邀请，访问员的撤回次数加 1，并在事务提交后邮件通知
     */
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(GsTask task, String reason) {
        GsTaskStateMachine.transit(task.getStatus(), GsTaskStatus.UNASSIGNED);
        withdrawTask(task, reason, false);
    }

    /** 停用收回允许清空待补正任务的承接关系，并保留原访问员答卷。 */
    @Transactional(rollbackFor = Exception.class)
    public void withdrawAfterDeactivation(GsTask task, String reason) {
        GsTaskStateMachine.requireDeactivationWithdrawal(task.getStatus());
        withdrawTask(task, reason, true);
        task.setStatus(GsTaskStatus.UNASSIGNED);
        task.setCurrentStep(null);
        task.setVisitorId(null);
    }

    private void withdrawTask(GsTask task, String reason, boolean deactivation) {
        lockAdmission(task);
        LambdaUpdateWrapper<GsTask> change = new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, task.getTaskId())
            .eq(GsTask::getStatus, task.getStatus())
            .set(GsTask::getStatus, GsTaskStatus.UNASSIGNED)
            .set(GsTask::getVisitorId, null)
            .set(GsTask::getCurrentStep, null)
            .set(GsTask::getReadyTime, null)
            .set(GsTask::getAssignedTime, null)
            .set(deactivation, GsTask::getQcSampled, false);
        if (task.getVisitorId() != null) {
            change.eq(GsTask::getVisitorId, task.getVisitorId());
        } else {
            change.isNull(GsTask::getVisitorId);
        }
        int rows = taskMapper.update(null, change);
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", task.getStatus());
        before.put("visitorId", task.getVisitorId());
        auditLogService.record(GsAuditLogService.BIZ_TASK, task.getTaskId(), "withdraw", before,
            Map.of("status", GsTaskStatus.UNASSIGNED), reason);
        if (task.getVisitorId() != null) {
            invitationService.revokeActiveOfTask(task.getTaskId(), task.getVisitorId(), "任务撤回");
            // 原访问员没传完的附件放弃分片并标已清除；已保存的留存备查
            uploadCleanupService.clearUploadingOf(task.getTaskId(), task.getVisitorId());
            // gs_visitor 是平台级表，直接带条件原子加一
            visitorMapper.update(null, new LambdaUpdateWrapper<GsVisitor>()
                .eq(GsVisitor::getVisitorId, task.getVisitorId())
                .setSql("withdrawn_count = withdrawn_count + 1"));
            notifyService.taskWithdrawn(visitorMapper.selectById(task.getVisitorId()), task, reason);
        }
    }

    /**
     * 访问员侧状态推进（开始填写、首次提交或补正重交）：
     * 状态机检查，带当前状态的条件更新，写审计。调用方须已锁任务行并在任务所属租户上下文中
     */
    @Transactional(rollbackFor = Exception.class)
    public void advance(GsTask task, String target, String action) {
        GsTaskStateMachine.transit(task.getStatus(), target);
        int rows = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, task.getTaskId())
            .eq(GsTask::getStatus, task.getStatus())
            .set(GsTask::getStatus, target));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", task.getStatus());
        before.put("visitorId", task.getVisitorId());
        auditLogService.record(GsAuditLogService.BIZ_TASK, task.getTaskId(), action, before,
            Map.of("status", target), null);
        task.setStatus(target);
    }

    /**
     * 审核流转（B10）：评分中、待重评、待 QC、待补正、已放行之间的转移。状态不变时只改步骤。
     * 带当前状态与当前步骤的条件更新，写审计。调用方须已锁任务行并在任务所属租户上下文中
     *
     * @param targetStatus 目标状态
     * @param targetStep   目标步骤，可空（退回访问员、放行后清空）
     * @param qcSampled    非空时写入 QC 抽样结果
     * @param releasedTime 非空时写入放行时间
     * @param action       审计动作
     */
    @Transactional(rollbackFor = Exception.class)
    public void moveReview(GsTask task, String targetStatus, String targetStep, Boolean qcSampled, Date releasedTime,
                           String action, String reason) {
        if (!targetStatus.equals(task.getStatus())) {
            GsTaskStateMachine.transit(task.getStatus(), targetStatus);
        }
        LambdaUpdateWrapper<GsTask> w = new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, task.getTaskId())
            .eq(GsTask::getStatus, task.getStatus())
            .set(GsTask::getStatus, targetStatus)
            .set(GsTask::getCurrentStep, targetStep)
            .set(qcSampled != null, GsTask::getQcSampled, qcSampled)
            .set(releasedTime != null, GsTask::getReleasedTime, releasedTime);
        if (task.getCurrentStep() == null) {
            w.isNull(GsTask::getCurrentStep);
        } else {
            w.eq(GsTask::getCurrentStep, task.getCurrentStep());
        }
        if (taskMapper.update(null, w) == 0) {
            throw new ServiceException(STALE);
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", task.getStatus());
        before.put("step", task.getCurrentStep());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", targetStatus);
        after.put("step", targetStep);
        auditLogService.record(GsAuditLogService.BIZ_TASK, task.getTaskId(), action, before, after, reason);
        task.setStatus(targetStatus);
        task.setCurrentStep(targetStep);
        if (qcSampled != null) {
            task.setQcSampled(qcSampled);
        }
        if (releasedTime != null) {
            task.setReleasedTime(releasedTime);
        }
    }

    /**
     * 取消：放行前任一状态进入已取消；未处理的待审批调价一并驳回
     */
    @Transactional(rollbackFor = Exception.class)
    public void cancel(GsTask task, String reason) {
        GsTaskStateMachine.transit(task.getStatus(), GsTaskStatus.CANCELLED);
        lockAdmission(task);
        int rows = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, task.getTaskId())
            .eq(GsTask::getStatus, task.getStatus())
            .set(GsTask::getStatus, GsTaskStatus.CANCELLED)
            .set(GsTask::getCancelReason, reason));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        // 任务行已被上面的条件更新锁住，再处理调价记录（加锁顺序：任务 再 调价记录）
        Long operator = currentUserId();
        List<GsPriceAdjust> pending = priceAdjustMapper.selectList(new LambdaQueryWrapper<GsPriceAdjust>()
            .eq(GsPriceAdjust::getTaskId, task.getTaskId()).eq(GsPriceAdjust::getStatus, "pending"));
        for (GsPriceAdjust adj : pending) {
            int n = priceAdjustMapper.update(null, new LambdaUpdateWrapper<GsPriceAdjust>()
                .eq(GsPriceAdjust::getAdjustId, adj.getAdjustId())
                .eq(GsPriceAdjust::getStatus, "pending")
                .set(GsPriceAdjust::getStatus, "rejected")
                .set(GsPriceAdjust::getApprover, operator)
                .set(GsPriceAdjust::getApproveTime, new Date())
                .set(GsPriceAdjust::getApproveRemark, "任务取消，自动驳回"));
            if (n > 0) {
                auditLogService.record(GsAuditLogService.BIZ_PRICE, adj.getAdjustId(), "reject",
                    Map.of("status", "pending"), Map.of("status", "rejected"), "任务取消，自动驳回");
            }
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", task.getStatus());
        before.put("visitorId", task.getVisitorId());
        auditLogService.record(GsAuditLogService.BIZ_TASK, task.getTaskId(), "cancel", before,
            Map.of("status", GsTaskStatus.CANCELLED), reason);
        // 撤销该任务的有效邀请，通知承接人
        List<GsInvitation> revoked = invitationService.revokeActiveOfTask(task.getTaskId(), null, "任务取消");
        // 被撤销的邀请（已发出、已接受）的访问员也要通知；承接人（已选中）在下面单独通知
        List<Long> pendingVisitorIds = revoked.stream()
            .filter(i -> GsInvitationStatus.OPEN.contains(i.getStatus()))
            .map(GsInvitation::getVisitorId).distinct().toList();
        if (!pendingVisitorIds.isEmpty()) {
            for (GsVisitor v : visitorMapper.selectList(new LambdaQueryWrapper<GsVisitor>()
                .in(GsVisitor::getVisitorId, pendingVisitorIds))) {
                notifyService.taskCancelled(v, task, reason);
            }
        }
        if (task.getVisitorId() != null) {
            notifyService.taskCancelled(visitorMapper.selectById(task.getVisitorId()), task, reason);
        }
    }

    /** 与考试交卷、确认承接保持相同的加锁顺序：先准入，再修改任务和邀请。 */
    private void lockAdmission(GsTask task) {
        if (task.getVisitorId() != null) {
            admissionMapper.lockKey(task.getRoundId() + ":" + task.getVisitorId());
        }
    }

    private static Long currentUserId() {
        try {
            return LoginHelper.getUserId();
        } catch (Exception e) {
            return null;
        }
    }
}
