package org.dromara.gs.task.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.invitation.domain.GsAdmission;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.Map;

/**
 * 开放问卷规则（02 文档 7.1）：任务有承接人、访问员已认证且账号正常、轮次不要求准入或本轮准入已通过，
 * 满足时待准入（gated）转为待执行（ready）并记录 ready_time，提醒计时从此开始。
 * 确认承接人、标记准入、访问员审核通过三处都调用 {@link #tryOpen}。
 * 调用方须已在正确的租户上下文里。
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsTaskOpenService {

    private final GsTaskMapper taskMapper;
    private final GsRoundMapper roundMapper;
    private final GsVisitorMapper visitorMapper;
    private final GsAdmissionMapper admissionMapper;
    private final GsAuditLogService auditLogService;

    /**
     * 开放规则的纯判断
     *
     * @param visitorVerified   访问员已认证且账号正常
     * @param admissionRequired 轮次是否要求准入
     * @param admissionPassed   本轮准入是否已通过
     */
    public static boolean canOpen(boolean visitorVerified, boolean admissionRequired, boolean admissionPassed) {
        return visitorVerified && (!admissionRequired || admissionPassed);
    }

    /**
     * 判断并推进一个任务。只处理待准入且有承接人的任务，条件不满足返回 false，不报错。
     * 在调用方的事务里执行；任务行状态以带条件的更新为准，已被别处改变时返回 false
     *
     * @param task 任务（使用其编号、状态、承接人，调用方应传入刚读取的数据）
     * @return 是否已转为待执行
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean tryOpen(GsTask task) {
        if (task == null || !GsTaskStatus.GATED.equals(task.getStatus()) || task.getVisitorId() == null) {
            return false;
        }
        GsVisitor visitor = visitorMapper.selectById(task.getVisitorId());
        boolean verified = visitor != null
            && GsVisitorConstants.AUTH_VERIFIED.equals(visitor.getAuthStatus())
            && GsVisitorConstants.STATUS_NORMAL.equals(visitor.getStatus());
        if (!verified) {
            return false;
        }
        GsRound round = roundMapper.selectById(task.getRoundId());
        if (round == null) {
            return false;
        }
        boolean required = Boolean.TRUE.equals(round.getAdmissionRequired());
        boolean passed = !required || admissionMapper.exists(new LambdaQueryWrapper<GsAdmission>()
            .eq(GsAdmission::getRoundId, task.getRoundId())
            .eq(GsAdmission::getVisitorId, task.getVisitorId())
            .eq(GsAdmission::getPassed, true));
        if (!canOpen(true, required, passed)) {
            return false;
        }
        GsTaskStateMachine.transit(GsTaskStatus.GATED, GsTaskStatus.READY);
        int rows = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, task.getTaskId())
            .eq(GsTask::getStatus, GsTaskStatus.GATED)
            .eq(GsTask::getVisitorId, task.getVisitorId())
            .set(GsTask::getStatus, GsTaskStatus.READY)
            .set(GsTask::getReadyTime, new Date()));
        if (rows == 0) {
            return false;
        }
        auditLogService.record(GsAuditLogService.BIZ_TASK, task.getTaskId(), "open",
            Map.of("status", GsTaskStatus.GATED), Map.of("status", GsTaskStatus.READY), null);
        return true;
    }
}
