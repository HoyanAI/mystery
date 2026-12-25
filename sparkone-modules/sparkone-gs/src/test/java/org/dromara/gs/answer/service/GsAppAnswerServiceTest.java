package org.dromara.gs.answer.service;

import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.domain.vo.GsAppQuestionnaireVo;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.questionnaire.engine.VisitorRenderFilter;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 下发问卷：隐藏题与内部字段不出现在输出里
 */
@Tag("dev")
@Tag("prod")
class GsAppAnswerServiceTest {

    private static final String SRC = """
        [{"type":"gsModule","field":"m_1","title":"迎宾","children":[
          {"type":"radio","field":"q_a","title":"是否问候","options":[{"label":"是","value":"o1","score":10},{"label":"否","value":"o2","score":0}],
           "gs":{"kind":"single","score":10,"weight":2,"scoreSource":"visitor","required":true,"hiddenFromClient":true,"jumps":{"o2":"q_h"}}},
          {"type":"input","field":"q_h","title":"隐藏题","gs":{"kind":"text","score":5,"scoreSource":"ck","hiddenFromVisitor":true,"required":true}},
          {"type":"rate","field":"q_r","title":"评分","gs":{"kind":"rating","maxRating":10,"score":4,"scoreSource":"visitor"}},
          {"type":"gsAttachment","field":"q_i","title":"照片","gs":{"kind":"image","attachmentFormats":["png","gif"],"max":3,"required":true}}
        ]},
         {"type":"gsModule","field":"m_2","title":"全隐藏","children":[
          {"type":"input","field":"q_x","title":"x","gs":{"kind":"text","hiddenFromVisitor":true,"score":1,"scoreSource":"ck"}}]}]
        """;

    private static GsAppTaskAccess.Visible visible() {
        JsonNode raw = QuestionnaireJson.read(SRC);
        ArrayNode filtered = VisitorRenderFilter.filter(raw);
        return new GsAppTaskAccess.Visible(7L, filtered, QuestionnaireSchemaParser.parse(filtered),
            QuestionnaireSchemaParser.parse(raw));
    }

    @Test
    void outputHasNoHiddenQuestionsOrInternalFields() {
        GsAppQuestionnaireVo vo = GsAppAnswerService.buildQuestionnaire(visible(), null);
        assertEquals(3, vo.getTotalCount(), "只统计访问员可见的题目");
        assertEquals(0, vo.getCompletedCount());
        String json = QuestionnaireJson.write(vo);
        assertFalse(json.contains("q_h"), "隐藏题 q_h 不下发（含跳转目标改写）");
        assertFalse(json.contains("q_x"));
        assertFalse(json.contains("全隐藏"), "题全被隐藏的模块也不下发");
        for (String forbidden : new String[] {"\"score\"", "\"weight\"", "scoreSource", "hiddenFromClient",
            "hiddenFromVisitor", "\"scoreMode\""}) {
            assertFalse(json.contains(forbidden), forbidden);
        }
        assertEquals(1, vo.getModules().size());
        assertEquals(List.of("q_a"), vo.getModules().get(0).getQuestionKeys());
        assertEquals(List.of("q_a"), vo.getQuestions().stream().map(GsAppQuestionnaireVo.QuestionRow::getQuestionKey).toList());
        assertFalse(json.contains("q_r") || json.contains("q_i") || json.contains("照片"));
        assertFalse(vo.isFinished());
    }

    @Test
    void noJumpTargetsReachVisitor() {
        GsAppQuestionnaireVo vo = GsAppAnswerService.buildQuestionnaire(visible(), null);
        assertTrue(vo.getQuestions().getFirst().getJumps().isEmpty());
        assertFalse(vo.getRenderSchema().toString().contains("jumps"));
        assertEquals("o1", vo.getQuestions().get(0).getOptions().get(0).getValue());
        assertEquals(Boolean.TRUE, vo.getQuestions().get(0).getRequired());
    }

    @Test
    void ratingAndAttachmentMeta() {
        GsAnswerSheet sheet = new GsAnswerSheet();
        sheet.setPendingQuestions("[\"q_r\",\"q_i\"]");
        sheet.setCompletedCount(1);
        GsAppQuestionnaireVo vo = GsAppAnswerService.buildQuestionnaire(visible(), sheet);
        assertEquals(3, vo.getTotalCount());
        assertEquals(1, vo.getCompletedCount());
        String json = QuestionnaireJson.write(vo);
        assertFalse(json.contains("q_a") || json.contains("q_i"), "续答不下发前后题");
        assertEquals(10, vo.getQuestions().getFirst().getMaxRating());
        sheet.setPendingQuestions("[\"q_i\"]");
        sheet.setCompletedCount(2);
        var photo = GsAppAnswerService.buildQuestionnaire(visible(), sheet);
        assertEquals(3, photo.getTotalCount());
        assertEquals(2, photo.getCompletedCount());
        GsAppQuestionnaireVo.AttachmentRule rule = photo.getQuestions().getFirst().getAttachment();
        sheet.setPendingQuestions("[]");
        sheet.setCompletedCount(3);
        var done = GsAppAnswerService.buildQuestionnaire(visible(), sheet);
        assertTrue(done.isFinished());
        assertEquals(3, done.getTotalCount());
        assertEquals(3, done.getCompletedCount());
        assertTrue(done.getQuestions().isEmpty() && done.getModules().isEmpty() && done.getRenderSchema().isEmpty());
        assertNotNull(rule);
        assertEquals("image", rule.getKind());
        assertEquals(List.of("png"), rule.getAccept(), "题目设置 png、gif 与白名单取交集");
        assertEquals(3, rule.getMaxCount());
        assertTrue(vo.getQuestions().get(0).getAttachment() == null);
        // 渲染结构同样不含内部字段
        String render = vo.getRenderSchema().toString();
        assertFalse(render.contains("\"score\"") || render.contains("scoreSource") || render.contains("q_h"));
    }

    @Test
    void visitorStatusMapping() {
        assertEquals("submitted", GsAppAnswerService.visitorStatus("scoring"));
        assertEquals("submitted", GsAppAnswerService.visitorStatus("rescoring"));
        assertEquals("submitted", GsAppAnswerService.visitorStatus("qc"));
        assertEquals("submitted", GsAppAnswerService.visitorStatus("released"));
        assertEquals("ready", GsAppAnswerService.visitorStatus("ready"));
        assertEquals("returned", GsAppAnswerService.visitorStatus("returned"));
    }
}
