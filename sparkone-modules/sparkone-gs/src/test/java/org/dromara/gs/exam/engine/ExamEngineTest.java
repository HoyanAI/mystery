package org.dromara.gs.exam.engine;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 考题校验、判分与下发视图
 */
@Tag("dev")
@Tag("prod")
class ExamEngineTest {

    private static final List<ExamQuestion.Option> ABC = List.of(new ExamQuestion.Option("a", "甲"),
        new ExamQuestion.Option("b", "乙"), new ExamQuestion.Option("c", "丙"));

    private static ExamQuestion q(String key, String kind, int score, String... answer) {
        return new ExamQuestion(key, kind, "题干" + key, ABC, List.of(answer), score, "解析");
    }

    @Test
    void multiNeedsExactMatchSoChoosingEverythingFails() {
        List<ExamQuestion> qs = List.of(q("q1", "multi", 5, "a", "b"));
        assertTrue(ExamGrader.grade(qs, Map.of("q1", List.of("b", "a")), 100).passed());
        assertEquals(0, ExamGrader.grade(qs, Map.of("q1", List.of("a")), 100).score());
        ExamGrader.Result all = ExamGrader.grade(qs, Map.of("q1", List.of("a", "b", "c")), 100);
        assertEquals(0, all.score());
        assertEquals(List.of("q1"), all.wrongKeys());
    }

    @Test
    void passRateUsesExactComparison() {
        // 2/3 = 66.67%，67% 及格线不能因取整而通过
        List<ExamQuestion> qs = List.of(q("q1", "single", 1, "a"), q("q2", "single", 1, "a"), q("q3", "single", 1, "a"));
        Map<String, List<String>> answers = Map.of("q1", List.of("a"), "q2", List.of("a"));
        assertFalse(ExamGrader.grade(qs, answers, 67).passed());
        assertTrue(ExamGrader.grade(qs, answers, 66).passed());
        assertEquals(List.of("q3"), ExamGrader.grade(qs, answers, 66).wrongKeys());
    }

    @Test
    void emptyPaperOrMissingAnswersNeverPass() {
        assertFalse(ExamGrader.grade(List.of(), Map.of(), 1).passed());
        assertFalse(ExamGrader.grade(List.of(q("q1", "single", 1, "a")), null, 1).passed());
        assertFalse(ExamGrader.grade(List.of(q("q1", "single", 1)), Map.of("q1", List.of()), 1).passed());
    }

    @Test
    void visitorViewHasNoAnswerScoreOrAnalysis() {
        String json = QuestionnaireJson.write(q("q1", "single", 5, "a").forVisitor());
        assertFalse(json.contains("answer") || json.contains("analysis") || json.contains("score") || json.contains("解析"), json);
    }

    @Test
    void draftKeepsUnfinishedQuestionsAndRoundTrips() {
        List<ExamQuestion> draft = ExamQuestions.normalizeDraft(List.of(
            new ExamQuestion("q1", "judge", " 对吗 ", null, List.of("true"), null, null),
            new ExamQuestion("q2", "single", null, null, null, 2, null)));
        assertEquals("对吗", draft.get(0).title());
        assertEquals(2, draft.get(0).options().size());
        assertEquals(1, draft.get(0).score());
        assertEquals(draft, ExamQuestions.read(QuestionnaireJson.write(draft)));
        assertEquals(List.of("第 2 题：题干不能为空", "第 2 题：至少要有两个选项", "第 2 题：没有设置正确答案"),
            ExamQuestions.checkPublish(draft));
    }

    @Test
    void draftRejectsBrokenStructure() {
        assertThrows(ServiceException.class, () -> ExamQuestions.normalizeDraft(List.of(q("q1", "single", 1), q("q1", "single", 1))));
        assertThrows(ServiceException.class, () -> ExamQuestions.normalizeDraft(List.of(q("q1", "text", 1))));
        assertThrows(ServiceException.class, () -> ExamQuestions.normalizeDraft(List.of(q("<b>", "single", 1))));
    }

    @Test
    void publishCheckCatchesWrongAnswers() {
        assertTrue(ExamQuestions.checkPublish(List.of(q("q1", "single", 1, "a"), q("q2", "multi", 1, "a", "c"))).isEmpty());
        assertEquals(List.of("第 1 题：只能有一个正确答案"), ExamQuestions.checkPublish(List.of(q("q1", "single", 1, "a", "b"))));
        assertEquals(List.of("第 1 题：正确答案不在选项里"), ExamQuestions.checkPublish(List.of(q("q1", "single", 1, "z"))));
        assertEquals(List.of("第 1 题：分值必须在 1 到 100 之间"), ExamQuestions.checkPublish(List.of(q("q1", "single", 0, "a"))));
        assertEquals(List.of("试卷至少要有一道题"), ExamQuestions.checkPublish(List.of()));
    }
}
