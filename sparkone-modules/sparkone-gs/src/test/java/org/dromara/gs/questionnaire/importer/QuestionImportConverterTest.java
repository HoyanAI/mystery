package org.dromara.gs.questionnaire.importer;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionImportVo;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.questionnaire.engine.ScriptMarkerValidator;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Tag("dev")
@Tag("prod")
class QuestionImportConverterTest {

    private static GsQuestionImportVo single(String module, String title) {
        GsQuestionImportVo v = new GsQuestionImportVo();
        v.setModuleName(module);
        v.setTitle(title);
        v.setKind("单选");
        v.setOptions("是|否");
        v.setOptionScores("10|0");
        v.setScore("10");
        v.setScoreSource("访问员");
        v.setRequired("是");
        return v;
    }

    private static GsQuestionImportVo text(String module, String title) {
        GsQuestionImportVo v = new GsQuestionImportVo();
        v.setModuleName(module);
        v.setTitle(title);
        v.setKind("单行文本");
        return v;
    }

    private static List<QuestionImportConverter.Row> rows(GsQuestionImportVo... vos) {
        List<QuestionImportConverter.Row> list = new ArrayList<>();
        int n = 2;
        for (GsQuestionImportVo v : vos) {
            list.add(new QuestionImportConverter.Row(n++, v));
        }
        return list;
    }

    private static String error(List<QuestionImportConverter.Row> rows, JsonNode draft) {
        return assertThrows(ServiceException.class, () -> QuestionImportConverter.convert(rows, draft)).getMessage();
    }

    @Test
    void multiModulesGroupConsecutiveAndPassParser() {
        GsQuestionImportVo multi = single("B 模块", "多选题");
        multi.setKind("多选");
        GsQuestionImportVo rating = text("B 模块", "评分题");
        rating.setKind("评分");
        rating.setScore("5");
        rating.setScoreSource("ai");
        GsQuestionImportVo img = text("A 模块", "拍照");
        img.setKind("图片");
        var r = QuestionImportConverter.convert(rows(single("A 模块", "问候"), text("A 模块", "备注"), multi, rating, img),
            QuestionnaireJson.MAPPER.createArrayNode());
        assertEquals(5, r.questionCount());
        assertEquals(3, r.moduleCount());
        JsonNode s = r.schema();
        assertEquals(3, s.size());
        assertEquals(2, s.get(0).get("children").size());
        JsonNode q0 = s.get(0).get("children").get(0);
        assertEquals("radio", q0.get("type").stringValue());
        assertEquals("single", q0.get("gs").get("kind").stringValue());
        assertEquals(2, q0.get("options").size());
        assertTrue(q0.get("options").get(0).get("value").stringValue().startsWith("o_"));
        assertEquals(5, s.get(1).get("children").get(1).get("gs").get("maxRating").intValue());
        assertEquals("gsAttachment", s.get(2).get("children").get(0).get("type").stringValue());
        assertTrue(ScriptMarkerValidator.validate(s).isEmpty());
        QuestionnaireSchema parsed = QuestionnaireSchemaParser.parse(s);
        assertTrue(parsed.problems().isEmpty(), parsed.problems().toString());
    }

    @Test
    void mergesIntoDraftTailModuleWithSameName() {
        var draft = QuestionImportConverter.convert(rows(single("迎宾", "q1")), QuestionnaireJson.MAPPER.createArrayNode()).schema();
        var r = QuestionImportConverter.convert(rows(text("迎宾", "q2"), text("收银", "q3")), draft);
        assertEquals(1, r.moduleCount());
        assertEquals(2, r.schema().size());
        assertEquals(2, r.schema().get(0).get("children").size());
        // 原草稿不被修改
        assertEquals(1, draft.get(0).get("children").size());
        // 标识不与草稿冲突
        assertTrue(QuestionnaireSchemaParser.parse(r.schema()).problems().isEmpty());
    }

    @Test
    void differentTailModuleCreatesNewModule() {
        var draft = QuestionImportConverter.convert(rows(single("迎宾", "q1")), QuestionnaireJson.MAPPER.createArrayNode()).schema();
        var r = QuestionImportConverter.convert(rows(text("收银", "q2")), draft);
        assertEquals(2, r.schema().size());
        assertEquals(1, r.moduleCount());
    }

    @Test
    void optionAndScoreCountMismatch() {
        GsQuestionImportVo v = single("A", "q");
        v.setOptionScores("10");
        String msg = error(rows(v), null);
        assertTrue(msg.contains("第 2 行：") && msg.contains("数量必须一致"), msg);
    }

    @Test
    void sliderPreservesScoreSeparatelyFromScaleAndRejectsChoiceOptions() {
        var slider = text("接待", "回应速度");
        slider.setKind("滑块");
        slider.setRequired("是");
        slider.setScore("10");
        slider.setScoreSource("访问员");
        var q = QuestionImportConverter.convert(rows(slider), null).schema().at("/0/children/0");
        assertEquals("slider", q.path("type").stringValue());
        assertEquals("rating", q.at("/gs/kind").stringValue());
        assertEquals(10, q.at("/gs/score").intValue());
        assertEquals(5, q.at("/gs/maxRating").intValue());
        assertEquals(0, q.at("/props/min").asInt(-1));
        assertEquals(5, q.at("/props/max").intValue());
        assertEquals(1, q.at("/props/step").intValue());
        slider.setOptions("慢|快");
        assertTrue(error(rows(slider), null).contains("第 2 行：该题型不需要填写选项"));
    }

    @Test
    void illegalKind() {
        GsQuestionImportVo v = text("A", "q");
        v.setKind("未知题型");
        assertTrue(error(rows(v), null).contains("第 2 行：题型不合法"));
    }

    @Test
    void choiceWithoutOptionsAndScoredWithoutSource() {
        GsQuestionImportVo v = single("A", "q");
        v.setOptions("");
        v.setOptionScores("");
        v.setScoreSource("");
        String msg = error(rows(v), null);
        assertTrue(msg.contains("至少需要两个选项"), msg);
        assertTrue(msg.contains("计分题必须填写评分来源"), msg);
    }

    @Test
    void choiceImportRequiresTwoOptions() {
        for (String kind : List.of("单选", "多选")) {
            GsQuestionImportVo v = single("A", "q");
            v.setKind(kind);
            v.setOptions("甲");
            v.setOptionScores("");
            assertTrue(error(rows(v), null).contains("至少需要两个选项"));
            v.setOptions("甲|乙");
            assertEquals(1, QuestionImportConverter.convert(rows(v), null).questionCount());
        }
    }

    @Test
    void optionalQuestionKeepsItsConfigurationWithoutRequiringAScoreSource() {
        var v = single("接待", "选答");
        v.setRequired("否");
        v.setScoreSource("");
        var imported = QuestionImportConverter.convert(rows(v), null);
        var q = QuestionnaireSchemaParser.parse(imported.schema()).questions().getFirst();
        assertFalse(q.scored());
        assertEquals(10, q.score.intValueExact());
    }

    @Test
    void hiddenScoredQuestionMustBeCk() {
        GsQuestionImportVo bad = single("A", "q");
        bad.setHiddenFromVisitor("是");
        bad.setScoreSource("AI");
        assertTrue(error(rows(bad), null).contains("评分来源必须是 CK"));
        GsQuestionImportVo ok = single("A", "q");
        ok.setHiddenFromVisitor("是");
        ok.setScoreSource("CK");
        assertEquals(1, QuestionImportConverter.convert(rows(ok), null).questionCount());
    }

    @Test
    void numberRangesAndYesNo() {
        GsQuestionImportVo v = single("A", "q");
        v.setScore("10001");
        v.setWeight("0");
        v.setRequired("也许");
        String msg = error(rows(v), null);
        assertTrue(msg.contains("分值不合法") && msg.contains("权重必须大于 0") && msg.contains("必答只能填"), msg);
        GsQuestionImportVo w = single("A", "q");
        w.setOptionScores("1.234|0");
        assertTrue(error(rows(w), null).contains("选项分值不合法"));
    }

    @Test
    void errorsAreCollectedPerRowAndNothingIsReturned() {
        GsQuestionImportVo bad1 = text("A", "");
        GsQuestionImportVo bad2 = text("", "q");
        String msg = error(rows(single("A", "ok"), bad1, bad2), null);
        assertTrue(msg.contains("\n第 3 行：题目不能为空"), msg);
        assertTrue(msg.contains("\n第 4 行：模块不能为空"), msg);
        assertFalse(msg.contains("第 2 行"));
    }

    @Test
    void scriptContentRejectedAtRow() {
        GsQuestionImportVo v = text("A", "<script>alert(1)</script>");
        assertTrue(error(rows(v), null).contains("第 2 行：内容包含不允许的脚本字符"));
    }

    @Test
    void overLimitRejectedAndLimitAccepted() {
        List<QuestionImportConverter.Row> ok = new ArrayList<>();
        for (int i = 0; i < QuestionImportConverter.MAX_QUESTIONS; i++) {
            ok.add(new QuestionImportConverter.Row(i + 2, text("A", "q" + i)));
        }
        assertEquals(500, QuestionImportConverter.convert(ok, null).questionCount());
        ok.add(new QuestionImportConverter.Row(999, text("A", "extra")));
        assertTrue(error(ok, null).contains("最多导入 500 道题"));
    }

    @Test
    void emptyFileRejected() {
        assertTrue(error(List.of(), null).contains("没有可导入的数据"));
    }
}
