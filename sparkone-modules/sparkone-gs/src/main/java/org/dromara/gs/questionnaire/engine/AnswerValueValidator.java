package org.dromara.gs.questionnaire.engine;

import org.dromara.common.core.exception.ServiceException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 访问员作答值的校验与归一化（纯 Java）。值的形状与 {@link JumpEngine}、{@link ScoreEngine} 一致：
 * <ul>
 * <li>single：选项值（字符串；数值型选项值按 {@code AnswerValues.normalizeNumber} 归一化为字符串），必须是题目的选项</li>
 * <li>multi：选项值数组（不重复），每个都必须是题目的选项</li>
 * <li>text、textarea：字符串，不超过 {@value #MAX_TEXT} 字</li>
 * <li>number：数值（或数值字符串），不超出 min、max，小数位不超过 precision（未设置按 6 位）</li>
 * <li>rating：大于 0 且不超过 maxRating 的数值，最多 2 位小数</li>
 * <li>date：{@code yyyy-MM-dd}；time：{@code HH:mm} 或 {@code HH:mm:ss}</li>
 * <li>image、audio、video、document：不接收作答值，附件走附件接口</li>
 * </ul>
 * 返回归一化后的值；返回 null 表示“清空该题”（null、空字符串、空数组）。校验不通过抛 {@link ServiceException}。
 *
 * @author jin
 */
public final class AnswerValueValidator {

    public static final int MAX_TEXT = 5000;
    /** 数值题未设置小数位时允许的最多小数位 */
    public static final int DEFAULT_PRECISION = 6;
    private static final BigDecimal MAX_ABS = new BigDecimal("1000000000000");
    private static final Pattern TIME = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d(:[0-5]\\d)?");

    private AnswerValueValidator() {
    }

    /** 题型是否是附件题 */
    public static boolean isAttachmentKind(String kind) {
        return "image".equals(kind) || "audio".equals(kind) || "video".equals(kind) || "document".equals(kind);
    }

    public static Object normalize(QuestionnaireSchema.Question q, Object raw) {
        if (raw == null) {
            return null;
        }
        return switch (q.kind) {
            case "single" -> single(q, raw);
            case "multi" -> multi(q, raw);
            case "text", "textarea" -> text(q, raw);
            case "number" -> number(q, raw);
            case "rating" -> rating(q, raw);
            case "date" -> date(q, raw);
            case "time" -> time(q, raw);
            default -> throw fail(q, "是附件题，请通过附件上传");
        };
    }

    private static Object single(QuestionnaireSchema.Question q, Object raw) {
        if (raw instanceof List<?> || raw instanceof java.util.Map<?, ?> || raw instanceof Boolean) {
            throw fail(q, "只能选一个选项");
        }
        String v = AnswerValues.asOptionValue(raw);
        if (v == null) {
            if (raw instanceof String) {
                return null;
            }
            throw fail(q, "选项不正确");
        }
        requireOption(q, v);
        return v;
    }

    private static Object multi(QuestionnaireSchema.Question q, Object raw) {
        if (!(raw instanceof List<?> list)) {
            throw fail(q, "多选的值必须是数组");
        }
        Set<String> picked = new LinkedHashSet<>();
        for (Object o : list) {
            if (o instanceof List<?> || o instanceof java.util.Map<?, ?> || o instanceof Boolean) {
                throw fail(q, "选项不正确");
            }
            String v = AnswerValues.asOptionValue(o);
            if (v == null) {
                throw fail(q, "选项不正确");
            }
            requireOption(q, v);
            if (!picked.add(v)) {
                throw fail(q, "选项重复");
            }
        }
        return picked.isEmpty() ? null : new ArrayList<>(picked);
    }

    private static void requireOption(QuestionnaireSchema.Question q, String v) {
        for (QuestionnaireSchema.Option o : q.options) {
            if (v.equals(o.value())) {
                return;
            }
        }
        throw fail(q, "不是有效的选项");
    }

    private static Object text(QuestionnaireSchema.Question q, Object raw) {
        if (!(raw instanceof String s)) {
            throw fail(q, "必须是文字");
        }
        if (s.isBlank()) {
            return null;
        }
        if (s.length() > MAX_TEXT) {
            throw fail(q, "不能超过 " + MAX_TEXT + " 字");
        }
        if (s.indexOf('\u0000') >= 0) {
            // PostgreSQL 的 jsonb 不接受 \u0000
            throw fail(q, "含有不支持的字符");
        }
        return s;
    }

    private static Object number(QuestionnaireSchema.Question q, Object raw) {
        BigDecimal v = parseNumber(q, raw);
        if (v == null) {
            return null;
        }
        if (v.abs().compareTo(MAX_ABS) > 0) {
            throw fail(q, "数值超出范围");
        }
        BigDecimal min = extraDecimal(q, "min");
        BigDecimal max = extraDecimal(q, "max");
        if (min != null && v.compareTo(min) < 0) {
            throw fail(q, "不能小于 " + min.stripTrailingZeros().toPlainString());
        }
        if (max != null && v.compareTo(max) > 0) {
            throw fail(q, "不能大于 " + max.stripTrailingZeros().toPlainString());
        }
        BigDecimal precision = extraDecimal(q, "precision");
        int digits = precision == null ? DEFAULT_PRECISION : Math.max(0, precision.intValue());
        if (scale(v) > digits) {
            throw fail(q, "小数位不能超过 " + digits + " 位");
        }
        return v.signum() == 0 ? BigDecimal.ZERO : v.stripTrailingZeros();
    }

    private static Object rating(QuestionnaireSchema.Question q, Object raw) {
        BigDecimal v = parseNumber(q, raw);
        if (v == null) {
            return null;
        }
        if (v.signum() <= 0 || v.compareTo(BigDecimal.valueOf(q.maxRating)) > 0) {
            throw fail(q, "评分必须在 1 到 " + q.maxRating + " 之间");
        }
        if (scale(v) > 2) {
            throw fail(q, "评分最多 2 位小数");
        }
        return v.stripTrailingZeros();
    }

    private static BigDecimal parseNumber(QuestionnaireSchema.Question q, Object raw) {
        if (raw instanceof String s) {
            if (s.isBlank()) {
                return null;
            }
            BigDecimal d = AnswerValues.asNumber(s);
            if (d == null) {
                throw fail(q, "必须是数字");
            }
            return d;
        }
        if (raw instanceof Number n) {
            if (n instanceof Double d && (d.isNaN() || d.isInfinite())) {
                throw fail(q, "必须是数字");
            }
            return AnswerValues.toBigDecimal(n);
        }
        throw fail(q, "必须是数字");
    }

    private static int scale(BigDecimal v) {
        return Math.max(0, v.stripTrailingZeros().scale());
    }

    private static BigDecimal extraDecimal(QuestionnaireSchema.Question q, String name) {
        Object o = q.extra.get(name);
        return o instanceof Number n ? AnswerValues.toBigDecimal(n) : null;
    }

    private static Object date(QuestionnaireSchema.Question q, Object raw) {
        if (!(raw instanceof String s)) {
            throw fail(q, "日期格式应为 yyyy-MM-dd");
        }
        if (s.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(s.trim()).toString();
        } catch (DateTimeParseException e) {
            throw fail(q, "日期格式应为 yyyy-MM-dd");
        }
    }

    private static Object time(QuestionnaireSchema.Question q, Object raw) {
        if (!(raw instanceof String s)) {
            throw fail(q, "时间格式应为 HH:mm");
        }
        if (s.isBlank()) {
            return null;
        }
        String t = s.trim();
        if (!TIME.matcher(t).matches()) {
            throw fail(q, "时间格式应为 HH:mm 或 HH:mm:ss");
        }
        return t;
    }

    private static ServiceException fail(QuestionnaireSchema.Question q, String msg) {
        String title = q.title == null ? q.key : q.title;
        return new ServiceException("「" + title + "」" + msg);
    }
}
