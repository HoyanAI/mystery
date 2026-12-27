package org.dromara.gs.invitation.service;

import cn.hutool.core.util.StrUtil;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.task.GsTaskStatus;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 提醒规则：取自轮次发布时的配置快照（reminderHoursEnabled、reminderHours、reminderDaysEnabled、reminderDays），
 * 没有快照或缺项时按默认（两项都开，72 小时、7 天）。
 * 小时提醒针对还没开始的任务（待执行），天数提醒针对没完成的任务（待执行、执行中）；都从 ready_time 起算
 *
 * @author jin
 */
public record GsReminderPolicy(boolean hoursEnabled, int hours, boolean daysEnabled, int days) {

    public static final String KIND_HOURS = "hours";
    public static final String KIND_DAYS = "days";
    /** 待考试提醒的类型前缀，与上面两类组合使用 */
    public static final String EXAM_PREFIX = "exam_";

    private static final long HOUR_MS = 3600_000L;
    private static final long DAY_MS = 24 * HOUR_MS;

    /**
     * 解析快照 JSON
     */
    public static GsReminderPolicy parse(String snapshot) {
        boolean hoursEnabled = true;
        int hours = 72;
        boolean daysEnabled = true;
        int days = 7;
        if (StrUtil.isNotBlank(snapshot)) {
            JsonNode node = QuestionnaireJson.read(snapshot);
            if (node.path("reminderHoursEnabled").isBoolean()) {
                hoursEnabled = node.path("reminderHoursEnabled").asBoolean();
            }
            if (node.path("reminderHours").isNumber()) {
                hours = node.path("reminderHours").asInt();
            }
            if (node.path("reminderDaysEnabled").isBoolean()) {
                daysEnabled = node.path("reminderDaysEnabled").asBoolean();
            }
            if (node.path("reminderDays").isNumber()) {
                days = node.path("reminderDays").asInt();
            }
        }
        return new GsReminderPolicy(hoursEnabled, hours, daysEnabled, days);
    }

    /**
     * 此刻应当发送的提醒类型。readyTime 为空（还没开放）不提醒
     */
    public List<String> dueKinds(String taskStatus, Date readyTime, Date now) {
        List<String> kinds = new ArrayList<>(2);
        if (readyTime == null || now == null) {
            return kinds;
        }
        long elapsed = now.getTime() - readyTime.getTime();
        boolean ready = GsTaskStatus.READY.equals(taskStatus);
        boolean doing = GsTaskStatus.DOING.equals(taskStatus);
        if (hoursEnabled && hours > 0 && ready && elapsed >= hours * HOUR_MS) {
            kinds.add(KIND_HOURS);
        }
        if (daysEnabled && days > 0 && (ready || doing) && elapsed >= days * DAY_MS) {
            kinds.add(KIND_DAYS);
        }
        return kinds;
    }

    /**
     * 该类型的时长数值（小时或天）
     */
    public int amount(String kind) {
        return KIND_HOURS.equals(kind) ? hours : days;
    }

    /**
     * 最短的提醒时长（毫秒），用于定时任务预过滤出可能到期的任务
     */
    public static long minimumWindowMillis() {
        return HOUR_MS;
    }
}
