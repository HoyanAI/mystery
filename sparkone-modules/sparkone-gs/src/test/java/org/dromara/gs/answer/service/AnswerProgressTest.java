package org.dromara.gs.answer.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@Tag("dev")
@Tag("prod")
class AnswerProgressTest {
    private final QuestionnaireSchema schema = QuestionnaireSchemaParser.parse("""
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
    private final GsAnswerSheet sheet = new GsAnswerSheet();

    private void confirm(String key, Map<String, Object> answers) {
        AnswerProgress.requireCurrent(schema, sheet, key);
        sheet.setPendingQuestions(QuestionnaireJson.write(AnswerProgress.advance(schema, sheet, answers).pending()));
    }

    @Test
    void draftDoesNotAdvanceAndPreviousAndFutureQuestionsCannotBeEdited() {
        assertEquals("q_start", AnswerProgress.current(schema, null));
        confirm("q_start", Map.of());
        assertThrows(ServiceException.class, () -> confirm("q_start", Map.of()));
        assertThrows(ServiceException.class, () -> confirm("q_8", Map.of()));
        assertEquals("q_3", AnswerProgress.current(schema, sheet));
        confirm("q_3", Map.of("q_3", "no"));
        assertEquals("q_8", AnswerProgress.current(schema, sheet));
        confirm("q_8", Map.of("q_3", "no", "q_8", "no"));
        assertNull(AnswerProgress.current(schema, sheet));
        assertThrows(ServiceException.class, () -> confirm("q_8", Map.of()));
    }

    @Test
    void correctionOpensNewQuestionsButKeepsUnaffectedAnswersLocked() {
        sheet.setPendingQuestions(AnswerProgress.forReturn(schema, Map.of("q_3", "no"), List.of("q_3")));
        var answers = Map.<String, Object>of("q_3", "yes");
        for (String key : List.of("q_3", "q_4", "q_5", "q_6", "q_7")) {
            confirm(key, answers);
        }
        assertNull(AnswerProgress.current(schema, sheet));
        assertThrows(ServiceException.class, () -> confirm("q_8", answers));
    }

    @Test
    void multipleCorrectionsFollowOrderAndOnlyDropConfirmedSkippedPrefix() {
        var original = Map.<String, Object>of("q_3", "no", "q_8", "no");
        sheet.setPendingQuestions(AnswerProgress.forReturn(schema, original, List.of("q_8", "q_start", "q_3")));
        confirm("q_start", original);
        confirm("q_3", original);
        assertEquals("q_8", AnswerProgress.current(schema, sheet));
        confirm("q_8", Map.of("q_3", "no", "q_8", "yes"));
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
