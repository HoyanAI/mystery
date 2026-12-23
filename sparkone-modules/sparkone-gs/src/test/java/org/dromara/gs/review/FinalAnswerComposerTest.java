package org.dromara.gs.review;

import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.review.FinalAnswerComposer.LayerItem;
import org.dromara.gs.review.FinalAnswerComposer.Result;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 最终值合成：层优先级、AI 失败转 CK、CK 改答案改变跳转、隐藏题需要判定、跳过的题不需要判定
 */
@Tag("dev")
@Tag("prod")
class FinalAnswerComposerTest {

    /**
     * q_a 单选（visitor 计分，满分 10，o2 跳到 q_c 即跳过 q_b）；q_b 文本 AI 计分 10；q_c 文本 CK 计分 20；
     * q_h 对访问员隐藏，仍须 CK 判定。pass_rate：总分母 40
     */
    private static final String SCHEMA = """
        [{"type":"gsModule","field":"m_1","title":"模块","children":[
          {"type":"radio","field":"q_a","title":"A","options":[{"label":"是","value":"o1","score":10},{"label":"否","value":"o2","score":0}],
           "gs":{"kind":"single","score":10,"required":true,"scoreSource":"visitor","jumps":{"o2":"q_c"}}},
          {"type":"input","field":"q_b","title":"B","gs":{"kind":"text","score":10,"required":true,"scoreSource":"ai"}},
          {"type":"input","field":"q_c","title":"C","gs":{"kind":"text","score":20,"required":true,"scoreSource":"ck"}},
          {"type":"input","field":"q_h","title":"H","gs":{"kind":"text","score":10,"required":true,"scoreSource":"ck","hiddenFromVisitor":true}}
        ]}]
        """;

    private final QuestionnaireSchema schema = QuestionnaireSchemaParser.parse(QuestionnaireJson.read(SCHEMA));

    private static LayerItem visitor(Object v, long t) {
        return new LayerItem(GsAnswerLayer.VISITOR, null, v, t);
    }

    private static LayerItem ai(String status, Object judged) {
        return new LayerItem(GsAnswerLayer.AI, status, judged == null ? Map.of() : Map.of("judged", judged), 0);
    }

    private static LayerItem ck(Map<String, Object> m, long t) {
        return new LayerItem(GsAnswerLayer.CK, null, m, t);
    }

    private static LayerItem appeal(Map<String, Object> m) {
        return new LayerItem(GsAnswerLayer.APPEAL, null, m, 0);
    }

    private Result compose(Map<String, List<LayerItem>> layers) {
        return FinalAnswerComposer.compose(schema, layers, "pass_rate");
    }

    private static Map<String, List<LayerItem>> base() {
        Map<String, List<LayerItem>> m = new HashMap<>();
        m.put("q_a", List.of(visitor("o1", 1)));
        m.put("q_b", List.of(visitor("文本B", 1), ai("ok", 8)));
        m.put("q_c", List.of(visitor("文本C", 1), ck(Map.of("judged", 15), 5)));
        m.put("q_h", List.of(ck(Map.of("judged", 5), 5)));
        return m;
    }

    @Test
    void optionalAiAndCkQuestionsKeepAnswersAndNeverRequireJudgement() {
        schema.questions().get(1).required = false;
        schema.questions().get(2).required = false;
        var layers = base();
        Result r = compose(layers);
        assertTrue(r.complete());
        assertEquals(100.0, r.total());
        for (String key : List.of("q_b", "q_c")) {
            assertFalse(r.questions().get(key).needsJudge());
            assertNull(r.questions().get(key).earned());
            assertNull(r.questions().get(key).judged());
        }
        assertEquals("文本B", r.questions().get("q_b").answer());
        layers.remove("q_c");
        layers.remove("q_b");
        assertTrue(compose(layers).complete());
    }

    @Test
    void allLayersPresentGivesTotal() {
        Result r = compose(base());
        assertTrue(r.complete());
        assertEquals(List.of(), r.missing());
        // (10 + 8 + 15) / 40
        assertEquals(82.5, r.total(), 1e-9);
        assertEquals(10.0, r.questions().get("q_a").earned(), 1e-9);
        assertEquals("ai", r.questions().get("q_b").layer());
        assertEquals(new BigDecimal("8"), r.questions().get("q_b").judged());
        assertEquals("visitor", r.questions().get("q_a").layer());
        assertNull(r.questions().get("q_a").judged());
        assertEquals(82.5, r.moduleScores().get("m_1"), 1e-9);
    }

    @Test
    void ckOverridesAiAndAppealOverridesCk() {
        Map<String, List<LayerItem>> l = base();
        l.put("q_b", List.of(visitor("x", 1), ai("ok", 8), ck(Map.of("judged", 3), 5)));
        Result r = compose(l);
        assertEquals("ck", r.questions().get("q_b").layer());
        assertEquals(0, new BigDecimal("3").compareTo(r.questions().get("q_b").judged()));
        assertEquals(3.0, r.questions().get("q_b").earned(), 1e-9);

        l.put("q_b", List.of(visitor("x", 1), ai("ok", 8), ck(Map.of("judged", 3), 5), appeal(Map.of("judged", 9))));
        Result r2 = compose(l);
        assertEquals("appeal", r2.questions().get("q_b").layer());
        assertEquals(9.0, r2.questions().get("q_b").earned(), 1e-9);
        // (10 + 9 + 15) / 40
        assertEquals(85.0, r2.total(), 1e-9);
    }

    @Test
    void ckCanChangeValueAndJudgeInOneLayer() {
        Map<String, List<LayerItem>> l = base();
        l.put("q_c", List.of(visitor("旧", 1), ck(Map.of("judged", 12, "value", "新"), 5)));
        Result r = compose(l);
        assertEquals("新", r.questions().get("q_c").answer());
        assertEquals(12.0, r.questions().get("q_c").earned(), 1e-9);
    }

    @Test
    void aiFailedOrPendingFallsToCk() {
        Map<String, List<LayerItem>> l = base();
        l.put("q_b", List.of(visitor("文本B", 1), ai("failed", null)));
        Result failed = compose(l);
        assertEquals(List.of("q_b"), failed.missing());
        assertFalse(failed.complete());
        assertNull(failed.total(), "缺判定时总分为空");
        assertNull(failed.moduleScores().get("m_1"), "模块内缺判定时模块分为空");
        assertNull(failed.questions().get("q_b").earned());
        assertTrue(failed.questions().get("q_b").needsJudge());

        l.put("q_b", List.of(visitor("文本B", 1), ai("pending", null)));
        assertEquals(List.of("q_b"), compose(l).missing());

        // 失败层即便带了 judged 也不采信
        l.put("q_b", List.of(visitor("文本B", 1), ai("failed", 9)));
        assertEquals(List.of("q_b"), compose(l).missing());

        // CK 判定后转为完整
        l.put("q_b", List.of(visitor("文本B", 1), ai("failed", null), ck(Map.of("judged", 6), 9)));
        Result fixed = compose(l);
        assertTrue(fixed.complete());
        assertEquals("ck", fixed.questions().get("q_b").layer());
        // (10 + 6 + 15) / 40
        assertEquals(77.5, fixed.total(), 1e-9);
    }

    @Test
    void ckChangingAnswerChangesJump() {
        Map<String, List<LayerItem>> l = base();
        // 访问员选 o1（不跳转）；CK 把 q_a 改成 o2：q_b 被跳过，不再需要判定也不计分母
        l.put("q_a", List.of(visitor("o1", 1), ck(Map.of("value", "o2"), 5)));
        l.put("q_b", List.of(visitor("文本B", 1), ai("failed", null)));
        Result r = compose(l);
        assertTrue(r.skipped().contains("q_b"));
        assertTrue(r.complete(), "被跳过的 AI 题不需要判定");
        assertEquals("o2", r.questions().get("q_a").answer());
        assertEquals("ck", r.questions().get("q_a").layer());
        assertEquals(0.0, r.questions().get("q_a").earned(), 1e-9);
        assertTrue(r.questions().get("q_b").skipped());
        assertNull(r.questions().get("q_b").earned());
        // (0 + 15) / (10 + 20)
        assertEquals(50.0, r.total(), 1e-9);
    }

    @Test
    void skippedQuestionNeedsNoJudgement() {
        Map<String, List<LayerItem>> l = new HashMap<>();
        l.put("q_a", List.of(visitor("o2", 1)));
        l.put("q_c", List.of(ck(Map.of("judged", 20), 5)));
        l.put("q_h", List.of(ck(Map.of("judged", 10), 5)));
        // q_b 被 q_a=o2 跳过，没有任何判定也不缺
        Result r = compose(l);
        assertTrue(r.skipped().contains("q_b"));
        assertTrue(r.complete());
        assertFalse(r.questions().get("q_b").needsJudge());
        // (0 + 20) / 30
        assertEquals(66.67, r.total(), 1e-9);
    }

    @Test
    void hiddenQuestionStillNeedsJudgementButDoesNotCount() {
        Map<String, List<LayerItem>> l = base();
        l.remove("q_h");
        Result r = compose(l);
        assertEquals(List.of("q_h"), r.missing());
        assertTrue(r.questions().get("q_h").needsJudge());
        l.put("q_h", List.of(ck(Map.of("judged", 10), 5)));
        Result done = compose(l);
        assertTrue(done.complete());
        assertEquals(new BigDecimal("10"), done.questions().get("q_h").judged());
        assertNull(done.questions().get("q_h").earned());
        assertEquals(82.5, done.total(), 1e-9);
    }

    @Test
    void visitorScoredQuestionIgnoresJudgedLayers() {
        Map<String, List<LayerItem>> l = base();
        // q_a 是访问员计分题：CK 层的 judged 不参与，得分由选项算出
        l.put("q_a", List.of(visitor("o1", 1), ck(Map.of("judged", 1), 5)));
        Result r = compose(l);
        assertEquals(10.0, r.questions().get("q_a").earned(), 1e-9);
        assertFalse(r.questions().get("q_a").needsJudge());
    }

    @Test
    void changedByVisitorWhenVisitorEditedAfterCk() {
        Map<String, List<LayerItem>> l = base();
        l.put("q_c", List.of(visitor("补正后", 100), ck(Map.of("judged", 15), 50)));
        assertTrue(compose(l).questions().get("q_c").changedByVisitor());
        l.put("q_c", List.of(visitor("原答案", 10), ck(Map.of("judged", 15), 50)));
        assertFalse(compose(l).questions().get("q_c").changedByVisitor());
        // 没有 CK 层就谈不上“修改过”
        l.put("q_c", List.of(visitor("补正后", 100)));
        assertFalse(compose(l).questions().get("q_c").changedByVisitor());
    }

    @Test
    void unansweredAiQuestionWithOkZeroIsComplete() {
        Map<String, List<LayerItem>> l = base();
        l.put("q_b", List.of(ai("ok", 0)));
        Result r = compose(l);
        assertTrue(r.complete());
        assertNull(r.questions().get("q_b").answer());
        assertEquals(0.0, r.questions().get("q_b").earned(), 1e-9);
    }

    @Test
    void weightedModeUsesSameFinalValues() {
        Result r = FinalAnswerComposer.compose(schema, base(), "weighted");
        // 各题权重 1：(10/10 + 8/10 + 15/20) / 3
        assertEquals(85.0, r.total(), 1e-9);
    }
}
