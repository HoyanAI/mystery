package org.dromara.gs.dispatch.service;

import cn.hutool.core.date.DateUtil;
import org.dromara.gs.task.GsTaskStatus;

import java.util.Date;
import java.util.List;

/**
 * “N 个月内做过本项目”的重复限制判断（N 取轮次快照里的 repeatLimitMonths，0 表示不限制）。
 * “做过”按本项目内该访问员已选中或已放行的任务判断：即已确认承接（待准入、待执行、执行中、评分中、待 QC、待补正）或已放行，
 * 时间以确认承接的时间（assigned_time）为准。已取消和待分配（承接人已清空）的不算
 *
 * @author jin
 */
public final class GsRepeatRule {

    /** 算作“已选中或已放行”的任务状态 */
    public static final List<String> COUNTED_STATUSES = List.of(
        GsTaskStatus.GATED, GsTaskStatus.READY, GsTaskStatus.DOING, GsTaskStatus.SCORING,
        GsTaskStatus.QC, GsTaskStatus.RETURNED, GsTaskStatus.RELEASED);

    /** 默认限制月数（轮次没有快照时） */
    public static final int DEFAULT_MONTHS = 6;

    private GsRepeatRule() {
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
