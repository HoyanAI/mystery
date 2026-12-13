package org.dromara.gs.questionnaire.engine;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 访问员渲染过滤：不含隐藏题与计分信息
 */
@Tag("dev")
@Tag("prod")
class VisitorRenderFilterTest {

    private static final String SRC = "[" + TestSchemas.module("m_1",
        TestSchemas.single("q_a", "\"score\":10,\"weight\":2,\"scoreSource\":\"visitor\",\"hiddenFromClient\":true,\"required\":true,\"jumps\":{\"o2\":\"q_h\"}"),
        TestSchemas.text("q_h", "\"score\":5,\"scoreSource\":\"ck\",\"hiddenFromVisitor\":true"),
        TestSchemas.text("q_c", "\"score\":5,\"scoreSource\":\"ai\"")) + ","
        + TestSchemas.module("m_2", TestSchemas.text("q_x", "\"hiddenFromVisitor\":true,\"score\":1,\"scoreSource\":\"ck\"")) + "]";

    @Test
    void removesHiddenQuestionsAndEmptyModules() {
        JsonNode out = VisitorRenderFilter.filter(TestSchemas.json(SRC));
        String s = out.toString();
        assertFalse(s.contains("q_h\"") && s.contains("\"field\":\"q_h\""));
        assertFalse(s.contains("\"field\":\"q_h\""));
        assertFalse(s.contains("q_x"));
        assertEquals(1, out.size(), "题全被隐藏的模块也去掉");
        assertEquals(2, out.get(0).get("children").size());
    }

    @Test
    void removesScoringInfo() {
        String s = VisitorRenderFilter.filter(TestSchemas.json(SRC)).toString();
        assertFalse(s.contains("\"score\""));
        assertFalse(s.contains("\"weight\""));
        assertFalse(s.contains("\"scoreSource\""));
        assertFalse(s.contains("\"hiddenFromClient\""));
        // 非计分信息保留
        assertTrue(s.contains("\"required\":true"));
        assertTrue(s.contains("\"label\":\"是\""));
    }

    @Test
    void jumpToHiddenQuestionRetargetsToNextVisible() {
        JsonNode out = VisitorRenderFilter.filter(TestSchemas.json(SRC));
        assertEquals("q_c", out.get(0).get("children").get(0).get("gs").get("jumps").get("o2").stringValue());
    }

    @Test
    void jumpToHiddenTailBecomesEnd() {
        String src = "[" + TestSchemas.module("m_1", TestSchemas.single("q_a", "\"jumps\":{\"o2\":\"q_h\"}"),
            TestSchemas.text("q_h", "\"hiddenFromVisitor\":true")) + "]";
        JsonNode out = VisitorRenderFilter.filter(TestSchemas.json(src));
        assertEquals(VisitorRenderFilter.END, out.get(0).get("children").get(0).get("gs").get("jumps").get("o2").stringValue());
    }

    @Test
    void doesNotMutateInput() {
        JsonNode in = TestSchemas.json(SRC);
        String before = in.toString();
        VisitorRenderFilter.filter(in);
        assertEquals(before, in.toString());
    }
}
