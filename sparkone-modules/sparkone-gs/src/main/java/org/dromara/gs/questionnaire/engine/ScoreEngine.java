package org.dromara.gs.questionnaire.engine;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 计分引擎（纯 Java）。规则：
 * <ul>
 * <li>每题得分 earned 落在 [0, score]：single 取所选选项分；multi 取选项分之和并封顶；rating 为 作答值 / maxRating x score；
 * 其他题型取判定层给出的 {@code {"judged": 数值}}。任何题型只要作答带判定得分，都以判定得分为准；
 * 判定包装里的 {@code value} 是作答内容（跳转、选项计算用）。未作答记 0。</li>
 * <li>计入分母的题：score &gt; 0、未被跳过，且对访问员和客户均可见。</li>
 * <li>pass_rate：Σearned / Σscore x 100；weighted：Σ(weight x earned / score) / Σweight x 100。
 * 模块分按模块内计入题算；总分按全部计入题算。分母为 0 时为 null。</li>
 * <li>取整规则：全程 BigDecimal 精确计算（数值取 JSON 的十进制文本，不经 double；除法保留 34 位有效数字），
 * 只在输出时四舍五入（HALF_UP）到 2 位小数。前端按同一规则实现。</li>
 * </ul>
 *
 * @author jin
 */
public final class ScoreEngine {

    public static final String PASS_RATE = "pass_rate";
    public static final String WEIGHTED = "weighted";

    private static final MathContext MC = MathContext.DECIMAL128;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** 计分结果。分数为 null 表示该项没有计分题 */
    public record Result(List<String> skipped, List<String> skippedModules,
                         Map<String, Double> questionScores, Map<String, Double> moduleScores,
                         Double total, List<String> missingRequired) {
    }

    private ScoreEngine() {
    }

    /** 计分模式是否合法 */
    public static boolean isValidMode(String mode) {
        return PASS_RATE.equals(mode) || WEIGHTED.equals(mode);
    }

    public static Result compute(QuestionnaireSchema schema, Map<String, Object> answers, String scoreMode) {
        if (!isValidMode(scoreMode)) {
            throw new IllegalArgumentException("不支持的计分模式：" + scoreMode);
        }
        JumpEngine.Result jump = JumpEngine.compute(schema, answers);
        Set<String> skipped = jump.skipped();
        Map<String, Double> questionScores = new LinkedHashMap<>();
        Map<String, Double> moduleScores = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        Acc total = new Acc();
        for (QuestionnaireSchema.Module m : schema.modules()) {
            Acc acc = new Acc();
            for (QuestionnaireSchema.Question q : m.questions) {
                Object a = answers.get(q.key);
                if (skipped.contains(q.key)) {
                    questionScores.put(q.key, null);
                    continue;
                }
                if (q.required && !AnswerValues.answered(a)) {
                    missing.add(q.key);
                }
                if (q.score.signum() <= 0 || q.hiddenFromVisitor || q.hiddenFromClient) {
                    questionScores.put(q.key, null);
                    continue;
                }
                BigDecimal earned = earned(q, a);
                questionScores.put(q.key, round(earned));
                acc.add(q, earned);
                total.add(q, earned);
            }
            moduleScores.put(m.key, acc.value(scoreMode));
        }
        return new Result(List.copyOf(skipped), List.copyOf(jump.skippedModules()), questionScores, moduleScores,
            total.value(scoreMode), missing);
    }

    static BigDecimal earned(QuestionnaireSchema.Question q, Object a) {
        BigDecimal judged = AnswerValues.judged(a);
        BigDecimal e;
        if (judged != null) {
            e = judged;
        } else if (!AnswerValues.answered(AnswerValues.content(a))) {
            e = BigDecimal.ZERO;
        } else {
            a = AnswerValues.content(a);
            switch (q.kind) {
                case "single" -> {
                    String v = AnswerValues.asOptionValue(a);
                    e = q.options.stream().filter(o -> o.value() != null && o.value().equals(v))
                        .map(QuestionnaireSchema.Option::score).findFirst().orElse(BigDecimal.ZERO);
                }
                case "multi" -> {
                    List<String> vs = AnswerValues.asOptionValues(a);
                    e = q.options.stream().filter(o -> vs.contains(o.value()))
                        .map(QuestionnaireSchema.Option::score).reduce(BigDecimal.ZERO, BigDecimal::add);
                }
                case "rating" -> {
                    BigDecimal n = AnswerValues.asNumber(a);
                    e = n == null || q.maxRating <= 0 ? BigDecimal.ZERO
                        : n.multiply(q.score).divide(BigDecimal.valueOf(q.maxRating), MC);
                }
                default -> e = BigDecimal.ZERO;
            }
        }
        return e.max(BigDecimal.ZERO).min(q.score);
    }

    static Double round(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /** 累加器 */
    private static final class Acc {
        BigDecimal earned = BigDecimal.ZERO;
        BigDecimal score = BigDecimal.ZERO;
        BigDecimal weighted = BigDecimal.ZERO;
        BigDecimal weight = BigDecimal.ZERO;

        void add(QuestionnaireSchema.Question q, BigDecimal e) {
            earned = earned.add(e);
            score = score.add(q.score);
            weighted = weighted.add(q.weight.multiply(e).divide(q.score, MC));
            weight = weight.add(q.weight);
        }

        Double value(String mode) {
            if (PASS_RATE.equals(mode)) {
                return score.signum() <= 0 ? null : round(earned.multiply(HUNDRED).divide(score, MC));
            }
            return weight.signum() <= 0 ? null : round(weighted.multiply(HUNDRED).divide(weight, MC));
        }
    }
}
