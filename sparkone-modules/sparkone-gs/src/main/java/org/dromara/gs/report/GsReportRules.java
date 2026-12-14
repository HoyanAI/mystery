package org.dromara.gs.report;

import cn.hutool.core.util.StrUtil;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 标准报告的纯规则：合格线、比率、答案显示文字、附件权限。不依赖 Spring 与数据库
 *
 * @author jin
 */
public final class GsReportRules {

    /** 轮次快照里没有合格线时用的默认值 */
    public static final BigDecimal DEFAULT_PASS_LINE = new BigDecimal("80");

    public static final String NO_AUDIO_PERMISSION = "没有查看录音的权限";
    public static final String NO_ATTACHMENT_PERMISSION = "没有查看附件的权限";

    private GsReportRules() {
    }

    /** 轮次配置快照里的合格线，缺失或不是数字时取 80 */
    public static BigDecimal passLineOf(String configSnapshot) {
        if (StrUtil.isBlank(configSnapshot)) {
            return DEFAULT_PASS_LINE;
        }
        JsonNode n = QuestionnaireJson.read(configSnapshot).path("passLine");
        if (n.isNumber()) {
            return new BigDecimal(n.asString()).setScale(2, RoundingMode.HALF_UP);
        }
        return DEFAULT_PASS_LINE;
    }

    /** 总分不低于合格线才算合格；总分为空不合格 */
    public static boolean isPassed(BigDecimal total, BigDecimal passLine) {
        return total != null && passLine != null && total.compareTo(passLine) >= 0;
    }

    /** 比率（百分数，0 到 100，保留 2 位小数）；分母为 0 返回 null */
    public static BigDecimal rate(long numerator, long denominator) {
        if (denominator <= 0) {
            return null;
        }
        return BigDecimal.valueOf(numerator).multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    /** 平均分保留 2 位小数；没有数据返回 null */
    public static BigDecimal scale2(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    /** 附件是否音频（按内容类型） */
    public static boolean isAudio(String contentType) {
        return contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("audio/");
    }

    /**
     * 附件权限：员工不受限；客户的音频类型看录音开关，其他看附件开关。无权限时抛出带原因的错误
     */
    public static void checkAttachment(boolean staff, boolean audioAllowed, boolean attachmentAllowed, String contentType) {
        if (staff) {
            return;
        }
        if (isAudio(contentType)) {
            if (!audioAllowed) {
                throw new ServiceException(NO_AUDIO_PERMISSION);
            }
        } else if (!attachmentAllowed) {
            throw new ServiceException(NO_ATTACHMENT_PERMISSION);
        }
    }

    /**
     * 答案显示文字。单选、多选转为选项显示文字（多选用“、”连接）；评分为 {@code x/max}；
     * 判定包装里没有作答内容（只有判定得分）、没有作答、附件题（图片、录音、视频、文档）返回 null，由分数列体现；
     * 其他题型原样转文字。未知的选项值按原值显示
     *
     * @param value 报告快照里的最终答案（可能是判定包装 {@code {"judged":..,"value":..}}）
     */
    public static String displayText(QuestionnaireSchema.Question q, Object value) {
        Object v = value instanceof Map<?, ?> m ? m.get("value") : value;
        if (v == null) {
            return null;
        }
        if (v instanceof String s && s.isEmpty()) {
            return null;
        }
        switch (q.kind) {
            case "single" -> {
                return optionLabel(q, v);
            }
            case "multi" -> {
                List<String> labels = new ArrayList<>();
                if (v instanceof List<?> list) {
                    for (Object o : list) {
                        labels.add(optionLabel(q, o));
                    }
                } else {
                    labels.add(optionLabel(q, v));
                }
                return labels.isEmpty() ? null : String.join("、", labels);
            }
            case "rating" -> {
                return v instanceof Number ? plain(v) + "/" + q.maxRating : plain(v);
            }
            case "image", "audio", "video", "document" -> {
                return null;
            }
            default -> {
                return v instanceof List<?> list
                    ? String.join("、", list.stream().map(GsReportRules::plain).toList()) : plain(v);
            }
        }
    }

    private static String optionLabel(QuestionnaireSchema.Question q, Object v) {
        String key = plain(v);
        for (QuestionnaireSchema.Option o : q.options) {
            if (o.value() != null && o.value().equals(key)) {
                return o.label();
            }
        }
        return key;
    }

    /** 值转文字：数字去掉多余的 0，不用科学计数法 */
    static String plain(Object v) {
        if (v instanceof Number n) {
            BigDecimal d = new BigDecimal(n.toString());
            return d.signum() == 0 ? "0" : d.stripTrailingZeros().toPlainString();
        }
        return String.valueOf(v);
    }
}
