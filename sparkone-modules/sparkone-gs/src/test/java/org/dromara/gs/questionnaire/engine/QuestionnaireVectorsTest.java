package org.dromara.gs.questionnaire.engine;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 跳转与计分共用测试用例：逐组断言。同一文件 B9 前端复用
 */
@Tag("dev")
@Tag("prod")
class QuestionnaireVectorsTest {

    @Test
    void allVectors() throws Exception {
        JsonNode root;
        try (InputStream in = getClass().getResourceAsStream("/gs/questionnaire-vectors.json")) {
            assertNotNull(in, "缺少 questionnaire-vectors.json");
            root = QuestionnaireJson.MAPPER.readTree(in);
        }
        JsonNode cases = root.get("cases");
        assertTrue(cases.size() >= 20, "用例组数不足 20");
        for (JsonNode c : cases) {
            String name = c.get("name").stringValue();
            QuestionnaireSchema schema = QuestionnaireSchemaParser.parse(c.get("schema"));
            if (!c.path("unpublishable").asBoolean(false)) {
                assertEquals(java.util.List.of(), PublishChecker.checkStructure(schema), name + "：用例本身结构不合法");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> answers = QuestionnaireJson.MAPPER.convertValue(c.get("answers"), Map.class);
            ScoreEngine.Result r = ScoreEngine.compute(schema, answers, c.get("scoreMode").stringValue());
            JsonNode e = c.get("expected");
            assertEquals(set(e.get("skipped")), new HashSet<>(r.skipped()), name + "：skipped");
            assertEquals(set(e.get("skippedModules")), new HashSet<>(r.skippedModules()), name + "：skippedModules");
            assertEquals(set(e.get("missingRequired")), new HashSet<>(r.missingRequired()), name + "：missingRequired");
            assertScore(e.get("total"), r.total(), name + "：total");
            for (var en : e.get("questionScores").properties()) {
                assertTrue(r.questionScores().containsKey(en.getKey()), name + "：缺少题 " + en.getKey());
                assertScore(en.getValue(), r.questionScores().get(en.getKey()), name + "：题 " + en.getKey());
            }
            for (var en : e.get("moduleScores").properties()) {
                assertTrue(r.moduleScores().containsKey(en.getKey()), name + "：缺少模块 " + en.getKey());
                assertScore(en.getValue(), r.moduleScores().get(en.getKey()), name + "：模块 " + en.getKey());
            }
        }
    }

    @Test
    void customerHiddenQuestionContributesNeitherPointsNorWeight() {
        var schema = TestSchemas.schema(
            TestSchemas.module("m_visible",
                TestSchemas.single("q_full", "\"score\":10,\"weight\":3,\"scoreSource\":\"visitor\""),
                TestSchemas.single("q_zero", "\"score\":10,\"weight\":1,\"scoreSource\":\"visitor\"")),
            TestSchemas.module("m_hidden",
                TestSchemas.single("q_internal",
                    "\"score\":10,\"weight\":9,\"scoreSource\":\"visitor\",\"hiddenFromClient\":true")));
        Map<String, Object> answers = Map.of("q_full", "o1", "q_zero", "o2", "q_internal", "o1");
        var weighted = ScoreEngine.compute(schema, answers, ScoreEngine.WEIGHTED);
        assertEquals(75.0, weighted.total());
        assertEquals(75.0, weighted.moduleScores().get("m_visible"));
        assertNull(weighted.moduleScores().get("m_hidden"));
        assertNull(weighted.questionScores().get("q_internal"));
        assertEquals(0.0, weighted.questionScores().get("q_zero"));
        assertEquals(List.of(), weighted.skipped());
        assertEquals(50.0, ScoreEngine.compute(schema, answers, ScoreEngine.PASS_RATE).total());
    }

    @Test
    void allHiddenLeavesTotalEmpty() {
        var schema = TestSchemas.schema(TestSchemas.module("m_hidden",
            TestSchemas.text("q_h", "\"score\":10,\"scoreSource\":\"ck\",\"hiddenFromVisitor\":true")));
        var result = ScoreEngine.compute(schema, Map.of("q_h", Map.of("judged", 8)), ScoreEngine.PASS_RATE);
        assertNull(result.total());
        assertNull(result.moduleScores().get("m_hidden"));
        assertEquals(List.of(), result.skipped());
    }

    private static Set<String> set(JsonNode arr) {
        Set<String> s = new HashSet<>();
        for (JsonNode n : arr) {
            s.add(n.stringValue());
        }
        return s;
    }

    private static void assertScore(JsonNode expected, Double actual, String msg) {
        if (expected == null || expected.isNull()) {
            assertNull(actual, msg);
        } else {
            assertNotNull(actual, msg);
            assertEquals(expected.doubleValue(), actual, 1e-9, msg);
        }
    }
}
