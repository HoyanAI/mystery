package org.dromara.gs.review;

import org.dromara.gs.config.domain.vo.GsAuditStep;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.task.GsTaskStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 审核流转与 QC 抽样（纯函数）
 */
@Tag("dev")
@Tag("prod")
class GsAuditFlowTest {

    private static final String THREE_STEPS = """
        {"qcSampleRate":35,"auditSteps":[
          {"key":"ck1","name":"一审","passTo":"ck2","returnTo":["visitor"]},
          {"key":"ck2","name":"二审","passTo":"qc","returnTo":["visitor","ck1"]},
          {"key":"qc","name":"QC 终审","passTo":"release","returnTo":["visitor","ck1","ck2"]}]}
        """;

    @Test
    void defaultTwoSteps() {
        List<GsAuditStep> steps = GsAuditFlow.parseSteps(null);
        assertEquals("ck", GsAuditFlow.firstStep(steps));
        assertTrue(GsAuditFlow.isFirst(steps, "ck"));
        assertEquals("qc", GsAuditFlow.next(steps, "ck"));
        assertEquals(GsAuditFlow.RELEASE, GsAuditFlow.next(steps, "qc"));
        assertFalse(GsAuditFlow.isQcStep(steps, "ck"));
        assertTrue(GsAuditFlow.isQcStep(steps, "qc"));
        assertEquals(GsTaskStatus.SCORING, GsAuditFlow.taskStatus(steps, "ck"));
        assertEquals(GsTaskStatus.QC, GsAuditFlow.taskStatus(steps, "qc"));
        assertEquals(List.of("visitor"), GsAuditFlow.returnTargets(steps, "ck"));
        assertEquals(List.of("visitor", "ck"), GsAuditFlow.returnTargets(steps, "qc"));
        assertEquals("访问员", GsAuditFlow.targetName(steps, "visitor"));
        assertEquals("CK 评分", GsAuditFlow.targetName(steps, "ck"));
        assertEquals(GsAuditFlow.DEFAULT_SAMPLE_RATE, GsAuditFlow.sampleRate(null));
    }

    @Test
    void snapshotWithoutStepsFallsBackToDefault() {
        List<GsAuditStep> steps = GsAuditFlow.parseSteps("{\"qcSampleRate\":50}");
        assertEquals(2, steps.size());
        assertEquals(50, GsAuditFlow.sampleRate("{\"qcSampleRate\":50}"));
    }

    @Test
    void customThreeSteps() {
        List<GsAuditStep> steps = GsAuditFlow.parseSteps(THREE_STEPS);
        assertEquals(List.of("ck1", "ck2", "qc"), steps.stream().map(GsAuditStep::getKey).toList());
        assertEquals("ck1", GsAuditFlow.firstStep(steps));
        assertEquals("ck2", GsAuditFlow.next(steps, "ck1"));
        assertEquals("qc", GsAuditFlow.next(steps, "ck2"));
        assertEquals(GsAuditFlow.RELEASE, GsAuditFlow.next(steps, "qc"));
        assertEquals(GsTaskStatus.SCORING, GsAuditFlow.taskStatus(steps, "ck1"));
        assertEquals(GsTaskStatus.SCORING, GsAuditFlow.taskStatus(steps, "ck2"));
        assertEquals(GsTaskStatus.QC, GsAuditFlow.taskStatus(steps, "qc"));
        assertFalse(GsAuditFlow.isFirst(steps, "ck2"));
        // 能退回到上一步
        assertEquals(List.of("visitor", "ck1"), GsAuditFlow.returnTargets(steps, "ck2"));
        assertEquals("二审", GsAuditFlow.targetName(steps, "ck2"));
        assertEquals(35, GsAuditFlow.sampleRate(THREE_STEPS));
    }

    @Test
    void unknownStepIsHandled() {
        List<GsAuditStep> steps = GsAuditFlow.defaultSteps();
        assertNull(GsAuditFlow.next(steps, "nope"));
        assertFalse(GsAuditFlow.isQcStep(steps, "nope"));
        assertEquals(List.of(), GsAuditFlow.returnTargets(steps, "nope"));
        assertEquals("nope", GsAuditFlow.targetName(steps, "nope"));
    }

    @Test
    void singleQcStepIsFirstAndQc() {
        List<GsAuditStep> steps = GsAuditFlow.parseSteps(QuestionnaireJson.write(java.util.Map.of("auditSteps", List.of(
            java.util.Map.of("key", "only", "name", "终审", "passTo", "release", "returnTo", List.of("visitor"))))));
        assertTrue(GsAuditFlow.isFirst(steps, "only"));
        assertTrue(GsAuditFlow.isQcStep(steps, "only"));
        assertEquals(GsTaskStatus.QC, GsAuditFlow.taskStatus(steps, "only"));
    }

    @Test
    void samplingBoundaries() {
        for (long id = 1; id <= 500; id++) {
            long taskId = 1_700_000_000_000_000_000L + id * 7919;
            assertTrue(GsAuditFlow.sampled(taskId, 100), "100% 全部抽中");
            assertFalse(GsAuditFlow.sampled(taskId, 0), "0% 全部不抽中");
            // 确定、可复现
            assertEquals(GsAuditFlow.sampled(taskId, 37), GsAuditFlow.sampled(taskId, 37));
        }
    }

    @Test
    void samplingIsMonotonicInRateAndRoughlyProportional() {
        int hit = 0;
        int n = 5000;
        for (int i = 0; i < n; i++) {
            long taskId = 1_700_000_000_000_000_000L + i * 4_294_967_311L;
            boolean at20 = GsAuditFlow.sampled(taskId, 20);
            boolean at60 = GsAuditFlow.sampled(taskId, 60);
            assertTrue(!at20 || at60, "比例调大后，已抽中的不会变成未抽中");
            if (at20) {
                hit++;
            }
        }
        double ratio = hit * 1.0 / n;
        assertTrue(ratio > 0.15 && ratio < 0.25, "20% 的抽中比例应接近 20%，实际 " + ratio);
    }

    @Test
    void sampleRateIsClamped() {
        assertEquals(100, GsAuditFlow.sampleRate("{\"qcSampleRate\":250}"));
        assertEquals(0, GsAuditFlow.sampleRate("{\"qcSampleRate\":-3}"));
    }
}
