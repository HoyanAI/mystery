package org.dromara.gs.dispatch.service;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 同一轮每人只能承接一家门店。轮次快照的 repeatLimitMonths 只控制跨轮次的项目限制。
 * “做过”按本项目内该访问员已选中或已放行的任务判断：即已确认承接（待准入、待执行、执行中、评分中、待重评、待 QC、待补正）或已放行，
 * 时间以确认承接的时间（assigned_time）为准。已取消和待分配（承接人已清空）的不算
 *
 * @author jin
 */
@Component
@RequiredArgsConstructor
public final class GsRepeatRule {

    /** 算作“已选中或已放行”的任务状态 */
    public static final List<String> COUNTED_STATUSES = List.of(
        GsTaskStatus.GATED, GsTaskStatus.READY, GsTaskStatus.DOING, GsTaskStatus.SCORING,
        GsTaskStatus.RESCORING, GsTaskStatus.QC, GsTaskStatus.RETURNED, GsTaskStatus.RELEASED);

    /** 默认限制月数（轮次没有快照时） */
    public static final int DEFAULT_MONTHS = 6;
    public static final String SAME_ROUND_REASON = "本轮已承接其他门店";

    private final GsTaskMapper taskMapper;

    /** 重复限制月数取轮次发布快照，兼容历史快照缺项。 */
    public static int monthsOf(GsRound round) {
        if (round != null && StrUtil.isNotBlank(round.getConfigSnapshot())) {
            JsonNode node = QuestionnaireJson.read(round.getConfigSnapshot()).path("repeatLimitMonths");
            if (node.isNumber()) {
                return node.asInt();
            }
        }
        return DEFAULT_MONTHS;
    }

    /** 本轮未分配任务共用的限制，按访问员返回。已发出和已接受的邀请均不占名额。 */
    public Map<Long, String> blockedReasons(GsRound round, Collection<Long> visitorIds, Date now) {
        return blockedReasons(round.getProjectId(), round.getRoundId(), null, visitorIds, monthsOf(round), now);
    }

    /** 一次查出本轮全部承接记录及项目窗口内的其他轮次记录，本轮限制优先。 */
    private Map<Long, String> blockedReasons(Long projectId, Long roundId, Long excludeTaskId,
                                              Collection<Long> visitorIds, int months, Date now) {
        if (visitorIds.isEmpty()) {
            return Map.of();
        }
        Date cutoff = cutoff(now, months);
        List<GsTask> assignments = taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
            .select(GsTask::getVisitorId, GsTask::getRoundId)
            .eq(GsTask::getProjectId, projectId)
            .ne(excludeTaskId != null, GsTask::getTaskId, excludeTaskId)
            .in(GsTask::getVisitorId, visitorIds)
            .in(GsTask::getStatus, COUNTED_STATUSES)
            .and(w -> w.eq(GsTask::getRoundId, roundId)
                .or(cutoff != null).ge(cutoff != null, GsTask::getAssignedTime, cutoff)));
        Map<Long, String> reasons = new HashMap<>();
        for (GsTask assignment : assignments) {
            if (roundId.equals(assignment.getRoundId())) {
                reasons.put(assignment.getVisitorId(), SAME_ROUND_REASON);
            } else {
                reasons.putIfAbsent(assignment.getVisitorId(), reason(months));
            }
        }
        return reasons;
    }

    /** 调用方在业务事务内、锁定任务行前取得项目承接锁。 */
    public void lockAssignment(String tenantId, GsTask task, Long visitorId) {
        taskMapper.lockProjectAssignment(tenantId + ":" + task.getProjectId() + ":" + visitorId);
    }

    /** 在项目承接锁内复查，避免读到尚未更新的承接记录。 */
    public void requireEligible(GsTask task, GsRound round, Long visitorId, Date now) {
        String reason = blockedReasons(task.getProjectId(), task.getRoundId(), task.getTaskId(),
            List.of(visitorId), monthsOf(round), now).get(visitorId);
        if (reason != null) {
            throw new ServiceException(reason);
        }
    }

    /**
     * 时间窗口起点：现在往前推 months 个月；不限制（months 小于等于 0）时返回 null
     */
    public static Date cutoff(Date now, int months) {
        return months <= 0 ? null : DateUtil.offsetMonth(now, -months);
    }

    /**
     * 是否触犯限制：开启限制且窗口内有承接记录
     */
    public static boolean blocked(int months, boolean hasAssignmentInWindow) {
        return months > 0 && hasAssignmentInWindow;
    }

    /**
     * 触犯时的提示
     */
    public static String reason(int months) {
        return "近 " + months + " 个月内已承接过本项目";
    }

    /**
     * 窗口内是否有承接记录：承接时间不早于窗口起点
     */
    public static boolean inWindow(Date assignedTime, Date cutoff) {
        return assignedTime != null && cutoff != null && !assignedTime.before(cutoff);
    }
}
