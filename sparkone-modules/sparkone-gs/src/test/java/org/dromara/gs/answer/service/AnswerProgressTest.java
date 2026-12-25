package org.dromara.gs.answer.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.questionnaire.engine.VisitorRenderFilter;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@Tag("dev")
@Tag("prod")
class AnswerProgressTest {
    private final JsonNode raw = QuestionnaireJson.read("""
        [{"field":"m_visit","type":"gsModule","children":[
          {"field":"q_start","gs":{"kind":"text"}},
          {"field":"q_3","gs":{"kind":"single","required":true,"jumps":{"no":"q_8","stop":"$end"}}},
          {"field":"q_ck","gs":{"kind":"text","hiddenFromVisitor":true}},
          {"field":"q_4","gs":{"kind":"text","required":true}},
          {"field":"q_5","gs":{"kind":"image","required":true}}]},
         {"field":"m_exit","type":"gsModule","children":[
          {"field":"q_6","gs":{"kind":"number"}},
          {"field":"q_7","gs":{"kind":"text"}},
          {"field":"q_8","gs":{"kind":"single","jumps":{"no":"$end"}}},
          {"field":"q_9","gs":{"kind":"text"}}]}]
        """);
    private final QuestionnaireSchema schema = QuestionnaireSchemaParser.parse(raw);
    private final GsAnswerSheet sheet = new GsAnswerSheet();

    private void assertProgress(int completed, int total, Map<String, Object> returnAnswers) {
        var filtered = VisitorRenderFilter.filter(raw);
        var visible = new GsAppTaskAccess.Visible(7L, filtered, QuestionnaireSchemaParser.parse(filtered), schema);
        var vo = GsAppAnswerService.buildQuestionnaire(visible, sheet, returnAnswers);
        assertEquals(completed, vo.getCompletedCount());
        assertEquals(total, vo.getTotalCount());
        assertEquals(completed == total, vo.isFinished());
    }

    private void confirm(String key, Map<String, Object> answers) {
        AnswerProgress.requireCurrent(schema, sheet, key);
        sheet.setPendingQuestions(QuestionnaireJson.write(AnswerProgress.advance(schema, sheet, answers).pending()));
        sheet.setCompletedCount(sheet.getCompletedCount() == null ? 1 : sheet.getCompletedCount() + 1);
    }

    @Test
    void draftDoesNotAdvanceAndPreviousAndFutureQuestionsCannotBeEdited() {
        assertEquals("q_start", AnswerProgress.current(schema, null));
        confirm("q_start", Map.of());
        assertThrows(ServiceException.class, () -> confirm("q_start", Map.of()));
        assertThrows(ServiceException.class, () -> confirm("q_8", Map.of()));
        assertEquals("q_3", AnswerProgress.current(schema, sheet));
        assertProgress(1, 8, Map.of());
        confirm("q_3", Map.of("q_3", "no"));
        assertEquals("q_8", AnswerProgress.current(schema, sheet));
        assertProgress(2, 4, Map.of());
        confirm("q_8", Map.of("q_3", "no", "q_8", "no"));
        assertNull(AnswerProgress.current(schema, sheet));
        assertProgress(3, 3, Map.of());
        assertThrows(ServiceException.class, () -> confirm("q_8", Map.of()));
    }

    @Test
    void correctionOpensNewQuestionsButKeepsUnaffectedAnswersLocked() {
        var original = Map.<String, Object>of("q_3", "no");
        sheet.setPendingQuestions(AnswerProgress.forReturn(schema, original, List.of("q_3")));
        assertProgress(0, 1, original);
        var answers = Map.<String, Object>of("q_3", "yes");
        confirm("q_3", answers);
        assertProgress(1, 5, answers);
        for (String key : List.of("q_4", "q_5", "q_6", "q_7")) {
            confirm(key, answers);
        }
        assertProgress(5, 5, answers);
        assertNull(AnswerProgress.current(schema, sheet));
        assertThrows(ServiceException.class, () -> confirm("q_8", answers));
    }

    @Test
    void multipleCorrectionsFollowOrderAndOnlyDropConfirmedSkippedPrefix() {
        var original = Map.<String, Object>of("q_3", "no", "q_8", "no");
        sheet.setPendingQuestions(AnswerProgress.forReturn(schema, original, List.of("q_8", "q_start", "q_3")));
        assertProgress(0, 3, original);
        assertProgress(0, 3, Map.of("q_start", "未确认的草稿", "q_3", "no", "q_8", "no"));
        confirm("q_start", original);
        assertProgress(1, 3, original);
        confirm("q_3", original);
        assertEquals("q_8", AnswerProgress.current(schema, sheet));
        assertProgress(2, 3, original);
        var answers = Map.<String, Object>of("q_3", "no", "q_8", "yes");
        confirm("q_8", answers);
        assertProgress(3, 4, answers);
        assertEquals("q_9", AnswerProgress.current(schema, sheet));
    }

    @Test
    void reverseJumpRetiresAnswersEvenIfAnotherReturnedQuestionWasSkipped() {
        sheet.setPendingQuestions(AnswerProgress.forReturn(schema, Map.of("q_3", "yes"), List.of("q_3", "q_5")));
        var step = AnswerProgress.advance(schema, sheet, Map.of("q_3", "no"));
        assertTrue(step.pending().isEmpty());
        assertEquals(Set.of("q_ck", "q_4", "q_5", "q_6", "q_7"), step.skipped());
    }

    @Test
    void rejectsInvalidCorrectionScopes() {
        for (var keys : List.of(List.<String>of(), List.of("q_4"), List.of("q_ck"), List.of("q_3", "q_3"), List.of("x"))) {
            assertThrows(ServiceException.class, () -> AnswerProgress.forReturn(schema, Map.of("q_3", "no"), keys));
        }
    }
}
