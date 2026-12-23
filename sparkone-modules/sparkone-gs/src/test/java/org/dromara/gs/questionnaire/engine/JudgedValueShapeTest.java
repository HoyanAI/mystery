package org.dromara.gs.questionnaire.engine;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 引擎对 {@code {"judged": 分数, "value": 作答}} 新形状的支持：跳转与选项计算看 value，计分以 judged 为准。
 * 旧形状（纯作答、仅 judged）的行为由 QuestionnaireVectorsTest 的共用数据保证不变
 */
@Tag("dev")
@Tag("prod")
class JudgedValueShapeTest {

    /** q_a 单选（o2 跳到 q_c，跳过 q_b），q_b 文本、q_c 文本，都计分 */
    private static QuestionnaireSchema schema() {
        return TestSchemas.schema(TestSchemas.module("m_1",
            TestSchemas.single("q_a", "\"required\":true,\"score\":10,\"scoreSource\":\"ck\",\"jumps\":{\"o2\":\"q_c\"}"),
            TestSchemas.text("q_b", "\"required\":true,\"score\":10,\"scoreSource\":\"ck\""),
            TestSchemas.text("q_c", "\"required\":true,\"score\":10,\"scoreSource\":\"ck\"")));
    }

    @Test
    void jumpLooksAtValueNotJudged() {
        // 判定包装里的 value 决定跳转：选 o2 跳过 q_b
        JumpEngine.Result r = JumpEngine.compute(schema(), Map.of("q_a", Map.of("judged", 5, "value", "o2")));
        assertEquals(List.of("q_b"), List.copyOf(r.skipped()));
        // 只有 judged 没有 value：没有答案，不跳转（与旧行为一致）
        assertTrue(JumpEngine.compute(schema(), Map.of("q_a", Map.of("judged", 5))).skipped().isEmpty());
        // value 选 o1 不跳转
        assertTrue(JumpEngine.compute(schema(), Map.of("q_a", Map.of("judged", 5, "value", "o1"))).skipped().isEmpty());
    }

    @Test
    void judgedWinsOverOptionScore() {
        QuestionnaireSchema s = schema();
        // 选项 o1 值 10 分，但判定得分 6：以判定为准
        ScoreEngine.Result r = ScoreEngine.compute(s, Map.of("q_a", Map.of("judged", 6, "value", "o1")), ScoreEngine.PASS_RATE);
        assertEquals(6.0, r.questionScores().get("q_a"), 1e-9);
    }

    @Test
    void valueOnlyUsesOptionScore() {
        QuestionnaireSchema s = schema();
        ScoreEngine.Result r = ScoreEngine.compute(s, Map.of("q_a", Map.of("value", "o1")), ScoreEngine.PASS_RATE);
        assertEquals(10.0, r.questionScores().get("q_a"), 1e-9);
        assertEquals(List.of("q_b", "q_c"), r.missingRequired());
    }

    @Test
    void judgedOnlyStillWorksAndIsCapped() {
        QuestionnaireSchema s = schema();
        ScoreEngine.Result r = ScoreEngine.compute(s, Map.of("q_b", Map.of("judged", new BigDecimal("99"))), ScoreEngine.PASS_RATE);
        assertEquals(10.0, r.questionScores().get("q_b"), 1e-9);
        ScoreEngine.Result r2 = ScoreEngine.compute(s, Map.of("q_b", Map.of("judged", new BigDecimal("7.5"))), ScoreEngine.PASS_RATE);
        assertEquals(7.5, r2.questionScores().get("q_b"), 1e-9);
    }

    @Test
    void jumpByValueSkipsAndRemovesFromDenominator() {
        // q_a 选 o2（判定 0 分）跳过 q_b；q_c 判定 10：分母 q_a + q_c = 20，得 10 -> 50
        ScoreEngine.Result r = ScoreEngine.compute(schema(), Map.of(
            "q_a", Map.of("judged", 0, "value", "o2"),
            "q_c", Map.of("judged", 10)), ScoreEngine.PASS_RATE);
        assertEquals(List.of("q_b"), r.skipped());
        assertNull(r.questionScores().get("q_b"));
        assertEquals(50.0, r.total(), 1e-9);
    }

    @Test
    void answeredCountsValueInsideWrapper() {
        // 必答检查：包装里有 value 或 judged 都算已作答，两者都没有不算
        QuestionnaireSchema s = TestSchemas.schema(TestSchemas.module("m_1",
            TestSchemas.text("q_b", "\"required\":true")));
        assertTrue(ScoreEngine.compute(s, Map.of("q_b", Map.of("value", "文本")), ScoreEngine.PASS_RATE).missingRequired().isEmpty());
        assertTrue(ScoreEngine.compute(s, Map.of("q_b", Map.of("judged", 3)), ScoreEngine.PASS_RATE).missingRequired().isEmpty());
        assertFalse(ScoreEngine.compute(s, Map.of("q_b", Map.of()), ScoreEngine.PASS_RATE).missingRequired().isEmpty());
    }
}
