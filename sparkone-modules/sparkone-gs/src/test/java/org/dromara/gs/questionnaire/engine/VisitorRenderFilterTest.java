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

    @Test
    void whitelistDropsUnknownKeysAndInternalFlags() {
        String src = "[{\"type\":\"gsModule\",\"field\":\"m_1\",\"title\":\"模块\",\"internal\":1,"
            + "\"props\":{\"title\":\"模块\",\"score\":9,\"weight\":2},\"children\":["
            + "{\"type\":\"radio\",\"field\":\"q_a\",\"title\":\"题\",\"secret\":\"x\",\"optionsTo\":\"props.options\","
            + "\"options\":[{\"label\":\"是\",\"value\":\"o1\",\"score\":10,\"remark\":\"r\"}],"
            + "\"props\":{\"placeholder\":\"p\",\"score\":3,\"nested\":{\"weight\":1,\"ok\":true},"
            + "\"options\":[{\"label\":\"是\",\"value\":\"o1\",\"score\":10}]},"
            + "\"gs\":{\"kind\":\"single\",\"required\":true,\"hiddenFromVisitor\":false,\"score\":10,\"weight\":1,"
            + "\"scoreSource\":\"visitor\",\"hiddenFromClient\":false,\"extraInternal\":\"y\",\"transcribe\":false}}]}]";
        JsonNode out = VisitorRenderFilter.filter(TestSchemas.json(src));
        JsonNode m = out.get(0);
        assertEquals(java.util.Set.of("type", "field", "title", "props", "children"), keys(m));
        assertEquals(java.util.Set.of("title"), keys(m.get("props")), "模块只保留 props.title");
        JsonNode q = m.get("children").get(0);
        assertEquals(java.util.Set.of("type", "field", "title", "optionsTo", "options", "props", "gs"), keys(q));
        assertEquals(java.util.Set.of("label", "value"), keys(q.get("options").get(0)));
        assertEquals(java.util.Set.of("placeholder", "nested", "options"), keys(q.get("props")));
        assertEquals(java.util.Set.of("ok"), keys(q.get("props").get("nested")));
        assertEquals(java.util.Set.of("label", "value"), keys(q.get("props").get("options").get(0)));
        assertEquals(java.util.Set.of("kind", "required", "transcribe"), keys(q.get("gs")),
            "gs 只保留白名单字段，hiddenFromVisitor:false 也不下发");
    }

    private static java.util.Set<String> keys(JsonNode n) {
        java.util.Set<String> s = new java.util.HashSet<>();
        n.propertyNames().forEach(s::add);
        return s;
    }

    @Test
    void whitelistKeepsRenderFields() {
        String src = "[" + TestSchemas.module("m_1", "{\"type\":\"gsAttachment\",\"field\":\"q_i\",\"title\":\"照片\",\"info\":\"提示\","
            + "\"gs\":{\"kind\":\"image\",\"attachmentFormats\":[\"png\"],\"max\":3,\"min\":1,\"precision\":2,\"maxRating\":5}}") + "]";
        JsonNode gs = VisitorRenderFilter.filter(TestSchemas.json(src)).get(0).get("children").get(0).get("gs");
        assertEquals(java.util.Set.of("kind", "attachmentFormats", "max", "min", "precision", "maxRating"), keys(gs));
        assertEquals("提示", VisitorRenderFilter.filter(TestSchemas.json(src)).get(0).get("children").get(0).get("info").stringValue());
    }

    /** 过滤并改写跳转后的结构上算出的可见题跳过集合，必须等于完整结构上 JumpEngine 的结果 */
    @Test
    void skipSetOnFilteredSchemaEqualsFullSchema() throws Exception {
        java.util.List<JsonNode> schemas = new java.util.ArrayList<>();
        try (java.io.InputStream in = getClass().getResourceAsStream("/gs/questionnaire-vectors.json")) {
            for (JsonNode c : QuestionnaireJson.MAPPER.readTree(in).get("cases")) {
                schemas.add(c.get("schema"));
            }
        }
        // 自补：跳到隐藏题（中间有可见题）、跳到隐藏题后接隐藏题再接可见题、跳到末尾的隐藏题
        schemas.add(TestSchemas.json("[" + TestSchemas.module("m_1",
            TestSchemas.single("q_a", "\"jumps\":{\"o2\":\"q_h1\"}"), TestSchemas.text("q_b", ""),
            TestSchemas.text("q_h1", "\"hiddenFromVisitor\":true,\"scoreSource\":\"ck\""),
            TestSchemas.text("q_h2", "\"hiddenFromVisitor\":true,\"scoreSource\":\"ck\""),
            TestSchemas.text("q_c", "")) + "]"));
        schemas.add(TestSchemas.json("[" + TestSchemas.module("m_1",
            TestSchemas.single("q_a", "\"jumps\":{\"o1\":\"q_h\"}"), TestSchemas.text("q_b", "")) + ","
            + TestSchemas.module("m_2", TestSchemas.text("q_h", "\"hiddenFromVisitor\":true,\"scoreSource\":\"ck\""))
            + "," + TestSchemas.module("m_3", TestSchemas.single("q_d", "\"jumps\":{\"o2\":\"$end\"}"),
            TestSchemas.text("q_e", "")) + "]"));
        int checked = 0;
        for (JsonNode raw : schemas) {
            QuestionnaireSchema full = QuestionnaireSchemaParser.parse(raw);
            QuestionnaireSchema visible = QuestionnaireSchemaParser.parse(VisitorRenderFilter.filter(raw));
            java.util.Set<String> visibleKeys = new java.util.HashSet<>();
            visible.questions().forEach(q -> visibleKeys.add(q.key));
            // 访问员只会回答可见的单选题：逐题逐选项各试一次，再试全部选第一个、全部选最后一个
            java.util.List<java.util.Map<String, Object>> scenarios = new java.util.ArrayList<>();
            scenarios.add(new java.util.HashMap<>());
            java.util.Map<String, Object> allFirst = new java.util.HashMap<>();
            java.util.Map<String, Object> allLast = new java.util.HashMap<>();
            for (QuestionnaireSchema.Question q : visible.questions()) {
                if (!"single".equals(q.kind) || q.options.isEmpty()) {
                    continue;
                }
                allFirst.put(q.key, q.options.get(0).value());
                allLast.put(q.key, q.options.get(q.options.size() - 1).value());
                for (QuestionnaireSchema.Option o : q.options) {
                    scenarios.add(new java.util.HashMap<>(java.util.Map.of(q.key, o.value())));
                }
            }
            scenarios.add(allFirst);
            scenarios.add(allLast);
            for (java.util.Map<String, Object> answers : scenarios) {
                java.util.Set<String> onFull = new java.util.HashSet<>(JumpEngine.compute(full, answers).skipped());
                onFull.retainAll(visibleKeys);
                java.util.Set<String> onVisible = new java.util.HashSet<>(JumpEngine.compute(visible, answers).skipped());
                assertEquals(onFull, onVisible, "answers=" + answers + " schema=" + raw);
                checked++;
            }
        }
        assertTrue(checked > 40, "场景数量过少：" + checked);
    }
}
