package org.dromara.gs.appeal;

import cn.hutool.core.util.StrUtil;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import tools.jackson.databind.JsonNode;

import java.time.ZoneId;
import java.util.Date;

/**
 * 申诉的纯规则：窗口计算、能否发起的原因、文本校验。不依赖 Spring 与数据库
 *
 * @author jin
 */
public final class GsAppealRules {

    /** 轮次快照里没有申诉窗口时的默认天数 */
    public static final int DEFAULT_WINDOW_DAYS = 7;
    public static final int MAX_CONTENT = 2000;
    public static final int MAX_NOTE = 500;

    public static final String STAFF_CANNOT = "仅客户账号可以发起申诉";
    public static final String NO_PERMISSION = "没有发起申诉的权限";
    public static final String HAS_OPEN = "该报告已有未关闭的申诉";
    public static final String WINDOW_PASSED = "已超过申诉期";
    public static final String NOT_RELEASED = "报告尚未放行";

    public static final String CLOSE_WITHDRAW = "客户撤回";
    public static final String CLOSE_CONFIRM = "客户确认结案";

    private GsAppealRules() {
    }

    /** 轮次配置快照里的申诉窗口天数，缺失、不是数字或为负时取 7 */
    public static int windowDaysOf(String configSnapshot) {
        if (StrUtil.isBlank(configSnapshot)) {
            return DEFAULT_WINDOW_DAYS;
        }
        JsonNode n = QuestionnaireJson.read(configSnapshot).path("appealWindowDays");
        if (n.isNumber() && n.asInt() >= 0) {
            return n.asInt();
        }
        return DEFAULT_WINDOW_DAYS;
    }

    /** 申诉截止时间：放行时间 + 窗口天数；没有放行时间返回 null */
    public static Date windowEnd(Date releasedTime, int days) {
        if (releasedTime == null) {
            return null;
        }
        return Date.from(releasedTime.toInstant().atZone(ZoneId.systemDefault()).plusDays(days).toInstant());
    }

    /** 是否仍在窗口内（截止时刻当刻仍可提交）；没有截止时间视为不在窗口内 */
    public static boolean inWindow(Date windowEnd, Date now) {
        return windowEnd != null && !now.after(windowEnd);
    }

    /**
     * 不能发起申诉的原因，可以发起返回 null。判断顺序：员工、没有权限、已有未关闭申诉、窗口已过
     *
     * @param staff      当前账号是员工
     * @param permitted  有 gs:appeal:submit 权限且资料里 appeal_allowed 为 1
     * @param hasOpen    该报告已有未关闭的申诉
     * @param windowEnd  申诉截止时间
     * @param now        当前时间
     */
    public static String cannotAppealReason(boolean staff, boolean permitted, boolean hasOpen, Date windowEnd, Date now) {
        if (staff) {
            return STAFF_CANNOT;
        }
        if (!permitted) {
            return NO_PERMISSION;
        }
        if (hasOpen) {
            return HAS_OPEN;
        }
        if (windowEnd == null) {
            return NOT_RELEASED;
        }
        if (!inWindow(windowEnd, now)) {
            return WINDOW_PASSED;
        }
        return null;
    }

    /** 必填文本：去首尾空白，空白或超长报错 */
    public static String requireText(String text, String label, int max) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) {
            throw new ServiceException(label + "不能为空");
        }
        if (t.length() > max) {
            throw new ServiceException(label + "不能超过 " + max + " 个字符");
        }
        return t;
    }

    /** 可选文本：空白返回 null，超长报错 */
    public static String optionalText(String text, String label, int max) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) {
            return null;
        }
        if (t.length() > max) {
            throw new ServiceException(label + "不能超过 " + max + " 个字符");
        }
        return t;
    }
}
