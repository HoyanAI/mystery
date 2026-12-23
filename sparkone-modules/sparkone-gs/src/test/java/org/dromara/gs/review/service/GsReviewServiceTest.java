package org.dromara.gs.review.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 判定得分校验与缺判定提示
 */
@Tag("dev")
@Tag("prod")
class GsReviewServiceTest {

    private static final String SCHEMA = """
        [{"type":"gsModule","field":"m_1","title":"模块","children":[
          {"type":"radio","field":"q_a","title":"访问员题","options":[{"label":"是","value":"o1","score":10},{"label":"否","value":"o2","score":0}],
           "gs":{"kind":"single","score":10,"required":true,"scoreSource":"visitor"}},
          {"type":"input","field":"q_b","title":"AI 题","gs":{"kind":"text","score":10,"required":true,"scoreSource":"ai"}},
          {"type":"input","field":"q_n","title":"不计分题","gs":{"kind":"text"}}
        ]}]
        """;

    private final QuestionnaireSchema schema = QuestionnaireSchemaParser.parse(QuestionnaireJson.read(SCHEMA));

    private QuestionnaireSchema.Question q(String key) {
        return schema.questions().stream().filter(x -> x.key.equals(key)).findFirst().orElseThrow();
    }

    @Test
    void judgedMustBeWithinRangeAndTwoDecimals() {
        assertDoesNotThrow(() -> GsReviewService.checkJudged(q("q_b"), new BigDecimal("0")));
        assertDoesNotThrow(() -> GsReviewService.checkJudged(q("q_b"), new BigDecimal("10")));
        assertDoesNotThrow(() -> GsReviewService.checkJudged(q("q_b"), new BigDecimal("7.25")));
        assertDoesNotThrow(() -> GsReviewService.checkJudged(q("q_b"), new BigDecimal("7.2500")));
        assertThrows(ServiceException.class, () -> GsReviewService.checkJudged(q("q_b"), new BigDecimal("-0.01")));
        assertThrows(ServiceException.class, () -> GsReviewService.checkJudged(q("q_b"), new BigDecimal("10.01")));
        assertThrows(ServiceException.class, () -> GsReviewService.checkJudged(q("q_b"), new BigDecimal("7.255")));
    }

    @Test
    void visitorScoredOrUnscoredQuestionsTakeNoJudgement() {
        assertThrows(ServiceException.class, () -> GsReviewService.checkJudged(q("q_a"), BigDecimal.ONE));
        assertThrows(ServiceException.class, () -> GsReviewService.checkJudged(q("q_n"), BigDecimal.ONE));
    }

    @Test
    void missingMessageListsTitles() {
        String msg = GsReviewService.missingMessage(schema, List.of("q_b", "q_a"));
        assertTrue(msg.contains("2"));
        assertTrue(msg.contains("「AI 题」"));
        assertTrue(msg.contains("「访问员题」"));
    }

    @Test
    void detailJsonUsesAgreedFieldNames() {
        org.dromara.gs.review.domain.vo.GsReviewDetailVo vo = new org.dromara.gs.review.domain.vo.GsReviewDetailVo();
        vo.setIsQcStep(true);
        org.dromara.gs.review.domain.vo.GsReviewDetailVo.QuestionRow row = new org.dromara.gs.review.domain.vo.GsReviewDetailVo.QuestionRow();
        row.setFinalValue(new org.dromara.gs.review.domain.vo.GsReviewDetailVo.FinalLayer());
        vo.getQuestions().add(row);
        tools.jackson.databind.JsonNode json = QuestionnaireJson.MAPPER.valueToTree(vo);
        assertTrue(json.has("isQcStep"), json.toString());
        assertTrue(json.get("questions").get(0).has("final"), json.toString());
        assertTrue(json.has("returnTargets") && json.has("missing") && json.has("steps") && json.has("modules"));
    }
}
