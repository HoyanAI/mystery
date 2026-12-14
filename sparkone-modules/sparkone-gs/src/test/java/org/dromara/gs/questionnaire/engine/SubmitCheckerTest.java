package org.dromara.gs.questionnaire.engine;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 提交检查：必填、跳转跳过不算缺、必传附件、隐藏题不检查
 */
@Tag("dev")
@Tag("prod")
class SubmitCheckerTest {

    private static final String IMG = "{\"type\":\"gsAttachment\",\"field\":\"q_img\",\"title\":\"门头照\","
        + "\"gs\":{\"kind\":\"image\",\"required\":true}}";

    private static QuestionnaireSchema schema() {
        return TestSchemas.schema(
            TestSchemas.module("m_1",
                TestSchemas.single("q_a", "\"required\":true,\"jumps\":{\"o2\":\"q_c\"}"),
                TestSchemas.text("q_b", "\"required\":true"),
                TestSchemas.text("q_c", "\"required\":true"),
                TestSchemas.text("q_h", "\"required\":true,\"hiddenFromVisitor\":true,\"scoreSource\":\"ck\"")),
            TestSchemas.module("m_2", IMG));
    }

    @Test
    void listsMissingRequiredAndAttachment() {
        List<SubmitChecker.Missing> m = SubmitChecker.check(schema(), Map.of(), Map.of());
        assertEquals(List.of("q_a", "q_b", "q_c", "q_img"), m.stream().map(SubmitChecker.Missing::questionKey).toList());
        assertEquals("未作答", m.get(0).reason());
        assertEquals("未上传附件", m.get(3).reason());
        assertEquals("门头照", m.get(3).title());
    }

    @Test
    void skippedByJumpIsNotMissing() {
        // q_a 选 o2 跳到 q_c，跳过 q_b
        List<SubmitChecker.Missing> m = SubmitChecker.check(schema(), Map.of("q_a", "o2", "q_c", "x"), Map.of("q_img", 1));
        assertTrue(m.isEmpty(), m.toString());
        // 选 o1 不跳，q_b 变成缺项
        m = SubmitChecker.check(schema(), Map.of("q_a", "o1", "q_c", "x"), Map.of("q_img", 1));
        assertEquals(List.of("q_b"), m.stream().map(SubmitChecker.Missing::questionKey).toList());
    }

    @Test
    void blankAnswerCountsAsMissingAndHiddenIsIgnored() {
        List<SubmitChecker.Missing> m = SubmitChecker.check(schema(),
            Map.of("q_a", "o1", "q_b", "  ", "q_c", "x"), Map.of("q_img", 2));
        assertEquals(List.of("q_b"), m.stream().map(SubmitChecker.Missing::questionKey).toList());
    }

    @Test
    void jumpedOverAttachmentIsNotRequired() {
        QuestionnaireSchema s = TestSchemas.schema(TestSchemas.module("m_1",
            TestSchemas.single("q_a", "\"jumps\":{\"o2\":\"$end\"}"), IMG));
        assertTrue(SubmitChecker.check(s, Map.of("q_a", "o2"), Map.of()).isEmpty());
        assertEquals(1, SubmitChecker.check(s, Map.of("q_a", "o1"), Map.of()).size());
    }
}
