package org.dromara.gs.questionnaire.engine;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.io.InputStream;
import java.util.HashSet;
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
