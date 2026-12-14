package org.dromara.gs.attachment;

import java.time.ZoneId;
import java.util.Date;

/**
 * 附件保存期限的纯规则：任务已放行或已取消，且距放行或取消时间满保存期限才清理。不依赖 Spring 与数据库
 *
 * @author jin
 */
public final class GsRetentionRules {

    /** 默认保存月数 */
    public static final int DEFAULT_MONTHS = 6;
    /** 清理后给用户看的提示 */
    public static final String CLEARED_MESSAGE = "附件已清理（超过保存期限）";

    private GsRetentionRules() {
    }

    /** 保存月数：不是正数时取默认值 */
    public static int monthsOrDefault(Integer months) {
        return months == null || months <= 0 ? DEFAULT_MONTHS : months;
    }

    /** 以月数计的清理分界时间：早于该时间放行或取消的任务，其附件可清理 */
    public static Date cutoffByMonths(Date now, int months) {
        return Date.from(now.toInstant().atZone(ZoneId.systemDefault()).minusMonths(months).toInstant());
    }

    /** 以天数计的清理分界时间（开发测试用，0 表示现在） */
    public static Date cutoffByDays(Date now, int days) {
        return Date.from(now.toInstant().atZone(ZoneId.systemDefault()).minusDays(Math.max(0, days)).toInstant());
    }

    /** 任务结束时间（放行时间，取消没有专门的时间用最后更新时间）是否已满期限，恰好等于分界视为满期 */
    public static boolean expired(Date endedTime, Date cutoff) {
        return endedTime != null && !endedTime.after(cutoff);
    }
}
