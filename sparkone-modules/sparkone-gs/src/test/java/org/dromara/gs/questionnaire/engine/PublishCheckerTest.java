package org.dromara.gs.questionnaire.engine;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.dromara.gs.questionnaire.engine.TestSchemas.module;
import static org.dromara.gs.questionnaire.engine.TestSchemas.schema;
import static org.dromara.gs.questionnaire.engine.TestSchemas.single;
import static org.dromara.gs.questionnaire.engine.TestSchemas.text;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 发布检查：每条规则一个反例一个正例
 */
@Tag("dev")
@Tag("prod")
class PublishCheckerTest {

    private static List<String> check(QuestionnaireSchema s) {
        return PublishChecker.check(s, Map.of(), true);
    }

    private static boolean has(List<String> problems, String part) {
        return problems.stream().anyMatch(p -> p.contains(part));
    }

    @Test
    void validSchemaPasses() {
        QuestionnaireSchema s = schema(module("m_1",
            single("q_a", "\"required\":true,\"score\":10,\"scoreSource\":\"visitor\",\"jumps\":{\"o2\":\"q_c\"}"),
            text("q_b", ""), text("q_c", "\"required\":true,\"score\":5,\"scoreSource\":\"ai\"")));
        assertEquals(List.of(), check(s));
    }

    @Test
    void emptyQuestionnaire() {
        assertTrue(has(check(schema()), "至少需要一个模块"));
        assertTrue(has(check(schema(module("m_1"))), "至少需要一个模块"));
    }

    @Test
    void topLevelMustBeModule() {
        QuestionnaireSchema s = QuestionnaireSchemaParser.parse(TestSchemas.json(
            "[" + text("q_x", "") + "," + module("m_1", text("q_a", "")) + "]"));
        assertTrue(has(check(s), "必须是 gsModule"));
    }

    @Test
    void fieldPrefixAndUnique() {
        assertTrue(has(check(schema(module("x_1", text("q_a", "")))), "必须以 m_ 开头"));
        assertTrue(has(check(schema(module("m_1", text("a", "")))), "必须以 q_ 开头"));
        assertTrue(has(check(schema(module("m_1", text("q_a", ""), text("q_a", "")))), "重复"));
        assertTrue(has(check(schema(module("m_1", text("q_a", "")), module("m_1", text("q_b", "")))), "重复"));
    }

    @Test
    void kindMustBeValid() {
        String bad = "{\"type\":\"input\",\"field\":\"q_a\",\"gs\":{\"kind\":\"slider\"}}";
        assertTrue(has(check(schema(module("m_1", bad))), "kind 不合法"));
    }

    @Test
    void nestedModuleRejected() {
        QuestionnaireSchema s = schema(module("m_1", module("m_2", text("q_a", ""))));
        assertTrue(has(check(s), "模块不能嵌套"));
    }

    @Test
    void scoredQuestionNeedsSource() {
        assertTrue(has(check(schema(module("m_1", text("q_a", "\"required\":true,\"score\":5")))), "必须设置评分来源"));
        assertTrue(has(check(schema(module("m_1", text("q_a", "\"required\":true,\"score\":5,\"scoreSource\":\"robot\"")))), "必须设置评分来源"));
        assertEquals(List.of(), check(schema(module("m_1", text("q_a", "\"required\":true,\"score\":5,\"scoreSource\":\"ck\"")))));
        // 选答题和零分题均不要求评分来源
        assertEquals(List.of(), check(schema(module("m_1", text("q_a", "\"required\":false,\"score\":5")))));
        assertEquals(List.of(), check(schema(module("m_1", text("q_a", "\"score\":0")))));
    }

    @Test
    void hiddenFromVisitorScoredMustBeCk() {
        assertTrue(has(check(schema(module("m_1", text("q_a", "\"required\":true,\"score\":5,\"scoreSource\":\"visitor\",\"hiddenFromVisitor\":true")))), "必须是 ck"));
        assertTrue(has(check(schema(module("m_1", text("q_a", "\"required\":true,\"score\":5,\"scoreSource\":\"ai\",\"hiddenFromVisitor\":true")))), "必须是 ck"));
        assertEquals(List.of(), check(schema(module("m_1", text("q_a", "\"required\":true,\"score\":5,\"scoreSource\":\"ck\",\"hiddenFromVisitor\":true")))));
    }

    @Test
    void jumpTargetMustExistAndBeAfter() {
        assertTrue(has(check(schema(module("m_1", single("q_a", "\"jumps\":{\"o2\":\"q_zz\"}"), text("q_b", "")))), "不存在"));
        assertTrue(has(check(schema(module("m_1", text("q_b", ""), single("q_a", "\"jumps\":{\"o2\":\"q_b\"}")))), "必须在本题之后"));
        assertTrue(has(check(schema(module("m_1", single("q_a", "\"jumps\":{\"o2\":\"q_a\"}"), text("q_b", "")))), "必须在本题之后"));
        assertEquals(List.of(), check(schema(module("m_1", single("q_a", "\"jumps\":{\"o2\":\"q_b\"}"), text("q_b", "")))));
    }

    @Test
    void jumpOnlyOnSingleAndOptionMustExist() {
        assertTrue(has(check(schema(module("m_1", text("q_a", "\"jumps\":{\"o1\":\"q_b\"}"), text("q_b", "")))), "不是单选题"));
        assertTrue(has(check(schema(module("m_1", single("q_a", "\"jumps\":{\"o9\":\"q_b\"}"), text("q_b", "")))), "选项值 o9 不存在"));
    }

    @Test
    void skippedRangeMustNotContainOtherJumpTarget() {
        // q_a 跳到 q_d，会跳过 q_c；q_b 的目标是 q_c
        String m = module("m_1", single("q_a", "\"jumps\":{\"o2\":\"q_d\"}"), single("q_b", "\"jumps\":{\"o2\":\"q_c\"}"),
            text("q_c", ""), text("q_d", ""));
        assertTrue(has(check(schema(m)), "会跳过题目 q_c"));
        // 正例：目标落在区间之外
        String ok = module("m_1", single("q_a", "\"jumps\":{\"o2\":\"q_b\"}"), single("q_b", "\"jumps\":{\"o2\":\"q_d\"}"),
            text("q_c", ""), text("q_d", ""));
        assertEquals(List.of(), check(schema(ok)));
    }

    @Test
    void unreachableQuestion() {
        // 必答单选 q_a 的两个选项都跳过 q_b
        String bad = module("m_1", single("q_a", "\"required\":true,\"jumps\":{\"o1\":\"q_c\",\"o2\":\"q_c\"}"), text("q_b", ""), text("q_c", ""));
        List<String> p = check(schema(bad));
        assertTrue(has(p, "到不了"));
        // 只有一个选项有跳转：可达
        assertEquals(List.of(), check(schema(module("m_1", single("q_a", "\"required\":true,\"jumps\":{\"o2\":\"q_c\"}"), text("q_b", ""), text("q_c", "")))));
        // 非必答：不算到不了
        assertEquals(List.of(), check(schema(module("m_1", single("q_a", "\"jumps\":{\"o1\":\"q_c\",\"o2\":\"q_c\"}"), text("q_b", ""), text("q_c", "")))));
    }

    @Test
    void publishedKindCannotChange() {
        QuestionnaireSchema s = schema(module("m_1", text("q_a", "")));
        assertTrue(has(PublishChecker.check(s, Map.of("q_a", "single"), true), "固定标识不能换题型"));
        assertEquals(List.of(), PublishChecker.check(s, Map.of("q_a", "text"), true));
    }

    @Test
    void trialRequired() {
        QuestionnaireSchema s = schema(module("m_1", text("q_a", "")));
        assertTrue(has(PublishChecker.check(s, Map.of(), false), "试填"));
        assertEquals(List.of(), PublishChecker.check(s, Map.of(), true));
    }

    @Test
    void returnsAllProblemsNotJustFirst() {
        QuestionnaireSchema s = schema(
            module("x_1", text("a", "\"required\":true,\"score\":5")),
            module("m_2", single("q_b", "\"jumps\":{\"o2\":\"q_zz\"}")));
        List<String> p = PublishChecker.check(s, Map.of(), false);
        assertTrue(has(p, "m_ 开头"));
        assertTrue(has(p, "q_ 开头"));
        assertTrue(has(p, "评分来源"));
        assertTrue(has(p, "不存在"));
        assertTrue(has(p, "试填"));
        assertTrue(p.size() >= 5);
    }

    @Test
    void optionsChecks() {
        String noOpts = "{\"type\":\"radio\",\"field\":\"q_a\",\"gs\":{\"kind\":\"single\"}}";
        assertTrue(has(check(schema(module("m_1", noOpts))), "至少需要两个选项"));
        String dup = "{\"type\":\"radio\",\"field\":\"q_a\",\"options\":[{\"label\":\"a\",\"value\":\"o1\"},{\"label\":\"b\",\"value\":\"o1\"}],\"gs\":{\"kind\":\"single\"}}";
        assertTrue(has(check(schema(module("m_1", dup))), "重复"));
    }

    @Test
    void singleAndMultiRequireTwoOptions() {
        for (String kind : List.of("single", "multi")) {
            String type = "single".equals(kind) ? "radio" : "checkbox";
            String prefix = "{\"type\":\"" + type + "\",\"field\":\"q_a\",\"gs\":{\"kind\":\"" + kind + "\"},\"options\":[";
            String first = "{\"label\":\"a\",\"value\":\"o1\"}";
            String second = "{\"label\":\"b\",\"value\":\"o2\"}";
            for (String options : List.of("", first)) {
                QuestionnaireSchema s = schema(module("m_1", prefix + options + "]}"));
                assertTrue(has(PublishChecker.checkOptionCounts(s), "至少需要两个选项"));
                assertTrue(has(check(s), "至少需要两个选项"));
            }
            assertEquals(List.of(), check(schema(module("m_1", prefix + first + "," + second + "]}"))));
        }
    }

    @Test
    void sameSourceMultipleBranchesIsFine() {
        // q_a 的 o1 跳到 q_c、o2 跳到 q_d：同一源题的区间互相包含目标是正常用法
        String opts3 = "{\"type\":\"radio\",\"field\":\"q_a\",\"options\":[{\"label\":\"a\",\"value\":\"o1\"},{\"label\":\"b\",\"value\":\"o2\"},{\"label\":\"c\",\"value\":\"o3\"}],"
            + "\"gs\":{\"kind\":\"single\",\"jumps\":{\"o1\":\"q_c\",\"o2\":\"q_d\"}}}";
        QuestionnaireSchema s = schema(module("m_1", opts3, text("q_b", ""), text("q_c", ""), text("q_d", "")));
        assertEquals(List.of(), check(s));
    }

    @Test
    void hiddenFromVisitorCannotHaveJumps() {
        String m = module("m_1", single("q_a", "\"hiddenFromVisitor\":true,\"jumps\":{\"o2\":\"q_b\"}"), text("q_b", ""));
        assertTrue(has(check(schema(m)), "对访问员隐藏，不能设置跳转"));
        assertEquals(List.of(), check(schema(module("m_1", single("q_a", "\"hiddenFromVisitor\":true"), text("q_b", "")))));
    }

    @Test
    void endSentinelIsValidTarget() {
        assertEquals(List.of(), check(schema(module("m_1", single("q_a", "\"jumps\":{\"o2\":\"$end\"}"), text("q_b", "")))));
        // 必答单选的所有选项都跳到末尾，后面的题到不了
        assertTrue(has(check(schema(module("m_1", single("q_a", "\"required\":true,\"jumps\":{\"o1\":\"$end\",\"o2\":\"$end\"}"), text("q_b", "")))), "到不了"));
    }
}
