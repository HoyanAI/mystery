package org.dromara.gs.questionnaire.engine;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 作答值的归一化。作答值可以是：选项值（字符串）、选项值数组、数值、文本，或判定得分 {@code {"judged": 数值}}。
 *
 * @author jin
 */
final class AnswerValues {

    private AnswerValues() {
    }

    /** 单选的选项值；非字符串/数值返回 null */
    static String asOptionValue(Object v) {
        if (v instanceof String s) {
            return s.isEmpty() ? null : s;
        }
        if (v instanceof Number n) {
            return normalizeNumber(toBigDecimal(n));
        }
        return null;
    }

    /** 数值转选项值文本：去掉多余的 0，不用科学计数法（1.0 与 1 同值） */
    static String normalizeNumber(BigDecimal d) {
        return d.signum() == 0 ? "0" : d.stripTrailingZeros().toPlainString();
    }

    static BigDecimal toBigDecimal(Number n) {
        return n instanceof BigDecimal b ? b : new BigDecimal(n.toString());
    }

    /** 多选的选项值列表 */
    static List<String> asOptionValues(Object v) {
        List<String> r = new ArrayList<>();
        if (v instanceof List<?> l) {
            for (Object o : l) {
                String s = asOptionValue(o);
                if (s != null) {
                    r.add(s);
                }
            }
        } else {
            String s = asOptionValue(v);
            if (s != null) {
                r.add(s);
            }
        }
        return r;
    }

    /** 判定得分，没有返回 null */
    static BigDecimal judged(Object v) {
        if (v instanceof Map<?, ?> m && m.get("judged") instanceof Number n) {
            return toBigDecimal(n);
        }
        return null;
    }

    /** 数值作答，没有返回 null */
    static BigDecimal asNumber(Object v) {
        if (v instanceof Number n) {
            return toBigDecimal(n);
        }
        if (v instanceof String s && !s.isBlank()) {
            try {
                return new BigDecimal(s.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** 是否算已作答 */
    static boolean answered(Object v) {
        if (v == null) {
            return false;
        }
        if (v instanceof String s) {
            return !s.isBlank();
        }
        if (v instanceof List<?> l) {
            return !l.isEmpty();
        }
        if (v instanceof Map<?, ?> m) {
            return m.get("judged") instanceof Number;
        }
        return true;
    }
}
