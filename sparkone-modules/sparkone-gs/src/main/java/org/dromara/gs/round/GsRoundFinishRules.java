package org.dromara.gs.round;

import org.dromara.gs.appeal.GsAppealRules;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 轮次完结前置条件的纯判断：任务全部放行或取消、没有未关闭的申诉、所有已放行任务的申诉窗口都已过
 * （最晚放行时间 + 窗口天数 &lt; 现在）。不依赖 Spring 与数据库
 *
 * @author jin
 */
public final class GsRoundFinishRules {

    private GsRoundFinishRules() {
    }

    /**
     * 不满足的条件，逐项一句话；全部满足返回空列表
     *
     * @param openTasks      未放行也未取消的任务数
     * @param openAppeals    未关闭的申诉数
     * @param latestReleased 该轮最晚放行时间，没有放行任务为 null
     * @param windowDays     快照里的申诉窗口天数
     * @param now            当前时间
     */
    public static List<String> blockers(long openTasks, long openAppeals, Date latestReleased, int windowDays, Date now) {
        List<String> list = new ArrayList<>();
        if (openTasks > 0) {
            list.add("还有 " + openTasks + " 个任务未放行或取消");
        }
        if (openAppeals > 0) {
            list.add("还有 " + openAppeals + " 个未关闭的申诉");
        }
        Date end = GsAppealRules.windowEnd(latestReleased, windowDays);
        if (end != null && GsAppealRules.inWindow(end, now)) {
            list.add("申诉窗口未过（最晚放行的任务申诉期 " + windowDays + " 天，到 "
                + new SimpleDateFormat("yyyy-MM-dd HH:mm").format(end) + " 才结束）");
        }
        return list;
    }

    /** 拼成给用户看的完整提示 */
    public static String message(List<String> blockers) {
        if (blockers.size() == 1) {
            return blockers.get(0) + "，不能完结";
        }
        // 多项时首行“不能完结：”，之后每项一行“序号、原因”，前端按换行拆分显示
        StringBuilder sb = new StringBuilder("不能完结：");
        for (int i = 0; i < blockers.size(); i++) {
            sb.append('\n').append(i + 1).append('、').append(blockers.get(i));
        }
        return sb.toString();
    }
}
