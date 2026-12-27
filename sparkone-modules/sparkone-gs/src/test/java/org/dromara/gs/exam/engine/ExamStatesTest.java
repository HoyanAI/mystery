package org.dromara.gs.exam.engine;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.exam.domain.GsExamAttempt;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 考试情况、题目乱序与交卷内容检查
 */
@Tag("dev")
@Tag("prod")
class ExamStatesTest {

    private static GsExamAttempt attempt(long version, String status, boolean passed, boolean voided) {
        GsExamAttempt a = new GsExamAttempt();
        a.setVersionId(version);
        a.setStatus(status);
        a.setPassed(passed);
        a.setVoided(voided);
        return a;
    }

    private static GsExamAttempt failed(long version) {
        return attempt(version, GsExamAttempt.SUBMITTED, false, false);
    }

    @Test
    void stateFollowsAttempts() {
        assertEquals(ExamStates.TODO, ExamStates.of(List.of(), 1L, 0).state());
        assertEquals(ExamStates.DOING, ExamStates.of(List.of(attempt(1, GsExamAttempt.DOING, false, false)), 1L, 0).state());
        assertEquals(ExamStates.FAILED, ExamStates.of(List.of(failed(1)), 1L, 0).state());
        assertEquals(ExamStates.PASSED,
            ExamStates.of(List.of(failed(1), attempt(1, GsExamAttempt.SUBMITTED, true, false)), 1L, 1).state());
    }

    @Test
    void limitCountsOnlyCurrentVersionAndUnvoided() {
        assertEquals(ExamStates.EXHAUSTED, ExamStates.of(List.of(failed(1), failed(1)), 1L, 2).state());
        // 换版后次数重新计算，展示用的总次数不变
        ExamStates.Progress switched = ExamStates.of(List.of(failed(1), failed(1)), 2L, 2);
        assertEquals(new ExamStates.Progress(ExamStates.FAILED, 0, 2), switched);
        // 后台重置过的不计入次数
        assertEquals(ExamStates.FAILED, ExamStates.of(List.of(failed(1),
            attempt(1, GsExamAttempt.SUBMITTED, false, true)), 1L, 2).state());
        // 最后一次机会正在考时，仍应能继续
        assertEquals(ExamStates.DOING, ExamStates.of(List.of(failed(1), failed(1),
            attempt(1, GsExamAttempt.DOING, false, false)), 1L, 2).state());
    }

    private static List<ExamQuestion> questions(int n) {
        return IntStream.rangeClosed(1, n).mapToObj(i -> new ExamQuestion("q" + i, i == 2 ? "multi" : "single", "题" + i,
            List.of(new ExamQuestion.Option("a", "甲"), new ExamQuestion.Option("b", "乙")), List.of("a"), 1, "")).toList();
    }

    @Test
    void shuffleIsStablePerAttempt() {
        List<ExamQuestion> source = questions(20);
        assertEquals(source, ExamQuestions.ordered(source, false, 9L));
        List<ExamQuestion> first = ExamQuestions.ordered(source, true, 9L);
        assertEquals(first, ExamQuestions.ordered(source, true, 9L));
        assertNotEquals(source, first);
        assertEquals(java.util.Set.copyOf(source), java.util.Set.copyOf(first));
    }

    @Test
    void answersMustBelongToPaper() {
        List<ExamQuestion> source = questions(2);
        assertEquals(Map.of("q2", List.of("a", "b")),
            ExamQuestions.checkAnswers(source, Map.of("q1", List.of(), "q2", List.of("a", "b", "a"))));
        assertThrows(ServiceException.class, () -> ExamQuestions.checkAnswers(source, Map.of("x", List.of("a"))));
        assertThrows(ServiceException.class, () -> ExamQuestions.checkAnswers(source, Map.of("q1", List.of("c"))));
        assertThrows(ServiceException.class, () -> ExamQuestions.checkAnswers(source, Map.of("q1", List.of("a", "b"))));
    }
}
