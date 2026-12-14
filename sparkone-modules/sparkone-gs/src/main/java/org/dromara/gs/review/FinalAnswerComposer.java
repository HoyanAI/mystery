package org.dromara.gs.review;

import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.questionnaire.engine.JumpEngine;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.ScoreEngine;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 最终值合成（纯函数，无数据库依赖）。逐题取最上层，优先级：申诉调整 &gt; CK &gt; AI（仅判定成功）&gt; 访问员。
 * <ul>
 * <li>最终答案：取 申诉 &gt; CK &gt; 访问员 里最上层有 {@code value} 的一层（CK 改过答案用 CK 的，否则用访问员的）。
 * 跳转用最终答案计算，所以 CK 改了单选答案后跳过集合随之变化。</li>
 * <li>判定得分：取 申诉 &gt; CK &gt; AI（judge_status = ok）里最上层有 {@code judged} 的一层。</li>
 * <li>访问员计分题（scoreSource = visitor）得分由引擎按最终答案算出；AI、CK 计分题以判定得分为准。</li>
 * <li>“需要判定”的题：没被跳过、分值大于 0、评分来源是 ai 或 ck。包括对访问员隐藏的题。没有判定得分的列入 missing，
 * 这样 AI 失败的题（失败层不参与）自然转给 CK。</li>
 * </ul>
 * 层的作答值形状：访问员层是作答本身；AI 层是 {@code {"judged": 分数}}；CK、申诉层是 {@code {"judged": 分数, "value": 答案}}（两个键都可省）。
 *
 * @author jin
 */
public final class FinalAnswerComposer {

    public static final String JUDGE_OK = "ok";
    public static final String JUDGE_FAILED = "failed";
    public static final String JUDGE_PENDING = "pending";

    /** 优先级从高到低（AI 层的取用另受 judge_status 限制） */
    private static final List<String> JUDGED_ORDER = List.of(GsAnswerLayer.APPEAL, GsAnswerLayer.CK, GsAnswerLayer.AI);
    private static final List<String> VALUE_ORDER = List.of(GsAnswerLayer.APPEAL, GsAnswerLayer.CK, GsAnswerLayer.VISITOR);

    /**
     * 某题某一层的作答
     *
     * @param judgeStatus AI 层的判定状态，其他层为 null
     * @param value       已解析的 JSON 值
     * @param time        该层最后修改时间（毫秒），用于判断访问员是否在 CK 判定之后又改过答案
     */
    public record LayerItem(String layer, String judgeStatus, Object value, long time) {
    }

    /**
     * 一题的最终值
     *
     * @param answer           最终答案，没有为 null
     * @param judged           最终判定得分（AI、CK 计分题），没有为 null
     * @param layer            决定该题最终值的层：需要判定的题是给出判定得分的层，其他题是给出答案的层；没有为 null
     * @param skipped          是否被跳过
     * @param needsJudge       是否需要判定得分
     * @param changedByVisitor 访问员在 CK（或申诉）处理之后又修改过答案
     * @param earned           该题得分；被跳过、不计分、缺判定时为 null
     */
    public record Final(Object answer, BigDecimal judged, String layer, boolean skipped, boolean needsJudge,
                        boolean changedByVisitor, Double earned) {
    }

    /**
     * 合成结果
     *
     * @param questions     题目标识 -&gt; 最终值（按题目顺序）
     * @param engineAnswers 交给计分引擎的作答
     * @param missing       缺判定的题标识
     * @param skipped       跳过集合
     * @param moduleScores  模块分；模块内有缺判定的题时为 null
     * @param total         总分；有缺判定的题时为 null
     * @param score         引擎原始结果（缺判定的题按 0 分计）
     */
    public record Result(Map<String, Final> questions, Map<String, Object> engineAnswers, List<String> missing,
                         Set<String> skipped, Map<String, Double> moduleScores, Double total, ScoreEngine.Result score) {
        /** 是否所有题都有最终值 */
        public boolean complete() {
            return missing.isEmpty();
        }
    }

    private FinalAnswerComposer() {
    }

    /**
     * @param layers 题目标识 -&gt; 各层作答
     */
    public static Result compose(QuestionnaireSchema schema, Map<String, List<LayerItem>> layers, String scoreMode) {
        Map<String, Object> answers = new LinkedHashMap<>();
        Map<String, String> answerLayer = new LinkedHashMap<>();
        for (QuestionnaireSchema.Question q : schema.questions()) {
            List<LayerItem> items = layers.getOrDefault(q.key, List.of());
            for (String layer : VALUE_ORDER) {
                LayerItem it = item(items, layer);
                Object v = it == null ? null : valueOf(it);
                if (present(v)) {
                    answers.put(q.key, v);
                    answerLayer.put(q.key, layer);
                    break;
                }
            }
        }
        Set<String> skipped = JumpEngine.compute(schema, answers).skipped();

        Map<String, Object> engine = new LinkedHashMap<>();
        Map<String, Final> out = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        Map<String, BigDecimal> judgedByKey = new LinkedHashMap<>();
        Map<String, String> judgedLayer = new LinkedHashMap<>();
        for (QuestionnaireSchema.Question q : schema.questions()) {
            List<LayerItem> items = layers.getOrDefault(q.key, List.of());
            BigDecimal judged = null;
            String jl = null;
            for (String layer : JUDGED_ORDER) {
                LayerItem it = item(items, layer);
                if (it == null || (GsAnswerLayer.AI.equals(layer) && !JUDGE_OK.equals(it.judgeStatus()))) {
                    continue;
                }
                BigDecimal j = judgedOf(it);
                if (j != null) {
                    judged = j;
                    jl = layer;
                    break;
                }
            }
            judgedByKey.put(q.key, judged);
            judgedLayer.put(q.key, jl);
            boolean isSkipped = skipped.contains(q.key);
            boolean needs = !isSkipped && judgeSource(q);
            if (needs && judged == null) {
                missing.add(q.key);
            }
            Object answer = answers.get(q.key);
            if (judgeSource(q)) {
                Map<String, Object> wrapped = new LinkedHashMap<>();
                wrapped.put("judged", judged == null ? BigDecimal.ZERO : judged);
                if (answer != null) {
                    wrapped.put("value", answer);
                }
                engine.put(q.key, wrapped);
            } else if (answer != null) {
                engine.put(q.key, answer);
            }
        }
        ScoreEngine.Result score = ScoreEngine.compute(schema, engine, scoreMode);

        for (QuestionnaireSchema.Question q : schema.questions()) {
            boolean isSkipped = skipped.contains(q.key);
            boolean needs = !isSkipped && judgeSource(q);
            BigDecimal judged = judgedByKey.get(q.key);
            Double earned = score.questionScores().get(q.key);
            if (needs && judged == null) {
                earned = null;
            }
            String layer = judgeSource(q) ? judgedLayer.get(q.key) : answerLayer.get(q.key);
            out.put(q.key, new Final(answers.get(q.key), judgeSource(q) ? judged : null, layer, isSkipped, needs,
                changedByVisitor(layers.getOrDefault(q.key, List.of())), earned));
        }

        Map<String, Double> moduleScores = new LinkedHashMap<>();
        for (QuestionnaireSchema.Module m : schema.modules()) {
            boolean hasMissing = m.questions.stream().anyMatch(q -> missing.contains(q.key));
            moduleScores.put(m.key, hasMissing ? null : score.moduleScores().get(m.key));
        }
        return new Result(out, engine, List.copyOf(missing), skipped, moduleScores,
            missing.isEmpty() ? score.total() : null, score);
    }

    /** 该题的得分是否来自判定层（分值大于 0 且评分来源是 ai 或 ck） */
    public static boolean judgeSource(QuestionnaireSchema.Question q) {
        return q.score.signum() > 0 && ("ai".equals(q.scoreSource) || "ck".equals(q.scoreSource));
    }

    private static boolean changedByVisitor(List<LayerItem> items) {
        LayerItem visitor = item(items, GsAnswerLayer.VISITOR);
        if (visitor == null || !present(visitor.value())) {
            return false;
        }
        long reviewed = Long.MIN_VALUE;
        for (String layer : List.of(GsAnswerLayer.CK, GsAnswerLayer.APPEAL)) {
            LayerItem it = item(items, layer);
            if (it != null) {
                reviewed = Math.max(reviewed, it.time());
            }
        }
        return reviewed != Long.MIN_VALUE && visitor.time() > reviewed;
    }

    private static LayerItem item(List<LayerItem> items, String layer) {
        for (LayerItem it : items) {
            if (layer.equals(it.layer())) {
                return it;
            }
        }
        return null;
    }

    /** 该层给出的答案：访问员层是作答本身，其他层取包装里的 value */
    private static Object valueOf(LayerItem it) {
        if (GsAnswerLayer.VISITOR.equals(it.layer())) {
            return it.value();
        }
        return it.value() instanceof Map<?, ?> m ? m.get("value") : null;
    }

    private static BigDecimal judgedOf(LayerItem it) {
        if (it.value() instanceof Map<?, ?> m && m.get("judged") instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        return null;
    }

    private static boolean present(Object v) {
        if (v == null) {
            return false;
        }
        if (v instanceof String s) {
            return !s.isBlank();
        }
        if (v instanceof List<?> l) {
            return !l.isEmpty();
        }
        return true;
    }
}
