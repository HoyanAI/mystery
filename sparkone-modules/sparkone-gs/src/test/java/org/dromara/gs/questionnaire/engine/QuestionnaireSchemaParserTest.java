package org.dromara.gs.questionnaire.engine;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 结构解析：合法结构与非法结构
 */
@Tag("dev")
@Tag("prod")
class QuestionnaireSchemaParserTest {

    private static String err(String json) {
        return assertThrows(SchemaParseException.class, () -> QuestionnaireSchemaParser.parse(json)).getMessage();
    }

    @Test
    void parsesContractExample() {
        String json = """
            [{"type":"gsModule","field":"m_1a2b","title":"迎宾","children":[
              {"type":"radio","field":"q_7c8d","title":"是否主动问候",
               "options":[{"label":"是","value":"o1","score":10},{"label":"否","value":"o2","score":0}],
               "gs":{"kind":"single","score":10,"weight":1,"required":true,"scoreSource":"visitor",
                     "hiddenFromVisitor":false,"hiddenFromClient":false,"transcribe":false,"jumps":{"o2":"q_9e0f"}}},
              {"type":"input","field":"q_9e0f","title":"备注","gs":{"kind":"text"}}]}]
            """;
        QuestionnaireSchema s = QuestionnaireSchemaParser.parse(json);
        assertEquals(1, s.modules().size());
        assertEquals(2, s.questions().size());
        QuestionnaireSchema.Question q = s.questions().get(0);
        assertEquals("q_7c8d", q.key);
        assertEquals("m_1a2b", q.moduleKey);
        assertEquals(0, q.score.compareTo(new java.math.BigDecimal("10")));
        assertTrue(q.required);
        assertEquals("q_9e0f", q.jumps.get("o2"));
        assertEquals(2, q.options.size());
        assertEquals(1, s.indexOf("q_9e0f"));
        assertEquals(-1, s.indexOf("q_none"));
        assertTrue(s.problems().isEmpty());
    }

    @Test
    void invalidStructures() {
        assertEquals("问卷结构为空", err(""));
        assertEquals("问卷结构不是合法的 JSON", err("[{"));
        assertEquals("问卷结构必须是规则数组", err("{}"));
        assertTrue(err("[1]").contains("第 1 个顶层元素不是对象"));
        assertTrue(err("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":{}}]").contains("第 1 个模块的 children 必须是数组"));
        assertTrue(err("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"title\":\"迎宾\",\"children\":[5]}]").contains("第 1 个模块「迎宾」第 1 题不是对象"));
        assertTrue(err("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":[{\"field\":\"q_a\",\"gs\":[]}]}]").contains("gs 必须是对象"));
        assertTrue(err("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":[{\"field\":\"q_a\",\"gs\":{\"kind\":\"text\",\"score\":\"10\"}}]}]").contains("score 必须是数字"));
        assertTrue(err("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":[{\"field\":\"q_a\",\"gs\":{\"kind\":\"text\",\"required\":\"yes\"}}]}]").contains("required 必须是布尔值"));
        assertTrue(err("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":[{\"field\":\"q_a\",\"gs\":{\"kind\":\"single\",\"jumps\":[]}}]}]").contains("jumps 必须是对象"));
        assertTrue(err("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":[{\"field\":\"q_a\",\"options\":{},\"gs\":{\"kind\":\"single\"}}]}]").contains("options 必须是数组"));
    }

    @Test
    void ruleProblemsAreCollectedNotThrown() {
        QuestionnaireSchema s = QuestionnaireSchemaParser.parse(
            "[{\"type\":\"input\",\"field\":\"q_x\"},{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":[{\"field\":\"q_a\"}]}]");
        assertEquals(2, s.problems().size());
        assertTrue(s.problems().get(0).contains("第 1 个顶层元素"));
        assertTrue(s.problems().get(1).contains("缺少 gs 块"));
    }

    private static String q(String gs) {
        return "[{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":[{\"field\":\"q_a\",\"title\":\"t\",\"gs\":{\"kind\":\"text\"" + gs + "}}]}]";
    }

    @Test
    void numberAndLengthLimits() {
        assertTrue(err(q(",\"score\":10001")).contains("超出范围"));
        assertTrue(err(q(",\"weight\":-10001")).contains("超出范围"));
        assertTrue(err(q(",\"score\":1.234")).contains("最多 2 位小数"));
        assertTrue(err(q(",\"maxRating\":0")).contains("maxRating"));
        assertTrue(err(q(",\"maxRating\":2.5")).contains("maxRating"));
        // 边界值与 1.50 这类尾零可以通过
        QuestionnaireSchema ok = QuestionnaireSchemaParser.parse(q(",\"score\":10000,\"weight\":1.50"));
        assertEquals(0, ok.questions().get(0).weight.compareTo(new java.math.BigDecimal("1.5")));
        String longField = "q_" + "a".repeat(63);
        assertTrue(err("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":[{\"field\":\"" + longField + "\",\"gs\":{\"kind\":\"text\"}}]}]").contains("field 超过 64"));
        assertTrue(err("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"title\":\"" + "标".repeat(201) + "\",\"children\":[]}]").contains("标题超过 200"));
        assertTrue(err("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":[{\"field\":\"q_a\",\"title\":\"" + "题".repeat(2001) + "\",\"gs\":{\"kind\":\"text\"}}]}]").contains("标题超过 2000"));
        QuestionnaireSchemaParser.parse("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"title\":\"" + "标".repeat(200) + "\",\"children\":[]}]");
    }

    @Test
    void numericOptionValueIsNormalized() {
        QuestionnaireSchema s = QuestionnaireSchemaParser.parse("[{\"type\":\"gsModule\",\"field\":\"m_1\",\"children\":[{\"field\":\"q_a\","
            + "\"options\":[{\"label\":\"a\",\"value\":1.0},{\"label\":\"b\",\"value\":10}],\"gs\":{\"kind\":\"single\"}}]}]");
        assertEquals("1", s.questions().get(0).options.get(0).value());
        assertEquals("10", s.questions().get(0).options.get(1).value());
    }
}
