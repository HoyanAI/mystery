package org.dromara.gs.exam.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.dispatch.service.GsAdmissionService;
import org.dromara.gs.exam.domain.GsExamAttempt;
import org.dromara.gs.exam.domain.GsExamPaper;
import org.dromara.gs.exam.domain.GsExamPaperVersion;
import org.dromara.gs.exam.domain.vo.GsExamStatsVo;
import org.dromara.gs.exam.engine.ExamQuestions;
import org.dromara.gs.exam.engine.ExamStates;
import org.dromara.gs.exam.mapper.GsExamAttemptMapper;
import org.dromara.gs.exam.mapper.GsExamPaperMapper;
import org.dromara.gs.exam.mapper.GsExamPaperVersionMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 轮次选卷、免考、实名拦截与统计
 */
@Tag("dev")
@Tag("prod")
class GsRoundExamServiceTest {

    private final GsExamPaperMapper papers = mock(GsExamPaperMapper.class);
    private final GsExamPaperVersionMapper versions = mock(GsExamPaperVersionMapper.class);
    private final GsExamAttemptMapper attempts = mock(GsExamAttemptMapper.class);
    private final GsAdmissionService admission = mock(GsAdmissionService.class);
    private final GsRoundExamService service = new GsRoundExamService(papers, versions, attempts, admission);
    private final GsExamPaper paper = new GsExamPaper();
    private final GsRound round = new GsRound();

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> c : List.of(GsExamPaper.class, GsExamPaperVersion.class, GsExamAttempt.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), c);
        }
    }

    @BeforeEach
    void data() {
        paper.setPaperId(7L);
        paper.setScope("project");
        paper.setProjectId(20L);
        paper.setStatus("0");
        paper.setReusePassed(true);
        when(papers.selectById(7L)).thenReturn(paper);
        GsExamPaperVersion v = new GsExamPaperVersion();
        v.setVersionId(70L);
        v.setPaperId(7L);
        v.setMaxAttempts(2);
        when(versions.selectById(70L)).thenReturn(v);
        when(versions.selectOne(any(), anyBoolean())).thenReturn(v);
        round.setRoundId(30L);
        round.setAdmissionRequired(true);
        round.setExamVersionId(70L);
    }

    @Test
    void versionMustBelongToProjectAndBeEnabled() {
        assertDoesNotThrow(() -> service.requireUsable(20L, 70L));
        assertDoesNotThrow(() -> service.requireUsable(20L, null));
        assertThrows(ServiceException.class, () -> service.requireUsable(21L, 70L));
        assertThrows(ServiceException.class, () -> service.requireUsable(20L, 71L));
        paper.setStatus("1");
        assertThrows(ServiceException.class, () -> service.requireUsable(20L, 70L));
        paper.setStatus("0");
        paper.setScope("global");
        assertThrows(ServiceException.class, () -> service.requireUsable(20L, 70L));
    }

    @Test
    void reuseNeedsSwitchAndPassedAttempt() {
        assertFalse(service.applyReuse(round, 9L));
        GsExamAttempt prior = new GsExamAttempt();
        prior.setVisitorId(9L);
        when(attempts.selectList(any())).thenReturn(List.of(prior));
        paper.setReusePassed(false);
        assertFalse(service.applyReuse(round, 9L));
        paper.setReusePassed(true);
        round.setAdmissionRequired(false);
        assertFalse(service.applyReuse(round, 9L));
        verifyNoInteractions(admission);
        round.setAdmissionRequired(true);
        assertTrue(service.applyReuse(round, 9L));
        verify(admission).pass(30L, 9L, GsAdmissionService.SOURCE_EXAM, null);
        when(attempts.exists(any())).thenReturn(true);
        assertFalse(service.applyReuse(round, 9L));
    }

    @Test
    void roundProgressUsesOldOngoingPaperAndShowsReusableInBatch() {
        GsExamAttempt ongoing = new GsExamAttempt();
        ongoing.setAttemptId(100L);
        ongoing.setVisitorId(9L);
        ongoing.setPaperId(6L);
        ongoing.setVersionId(60L);
        ongoing.setStatus(GsExamAttempt.DOING);
        GsExamAttempt reusable = new GsExamAttempt();
        reusable.setVisitorId(10L);
        when(attempts.selectList(any())).thenReturn(List.of(ongoing), List.of(reusable));
        var progress = service.progress(round, List.of(9L, 10L, 11L));
        assertEquals(ExamStates.DOING, progress.get(9L).state());
        assertEquals(ExamStates.REUSABLE, progress.get(10L).state());
        assertEquals(ExamStates.TODO, progress.get(11L).state());
    }

    @Test
    @SuppressWarnings("unchecked")
    void globalGateOnlyStopsUnverifiedWithPublishedPaper() {
        GsGlobalExamGate gate = new GsGlobalExamGate(papers, versions);
        GsVisitor v = new GsVisitor();
        v.setAuthStatus(GsVisitorConstants.AUTH_REGISTERED);
        try (var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(() -> TenantHelper.dynamic(anyString(), any(Supplier.class)))
                .thenAnswer(i -> ((Supplier<Object>) i.getArgument(1)).get());
            // 没有可用试卷时放行
            assertDoesNotThrow(() -> gate.requirePassed(v));
            when(papers.selectOne(any(), anyBoolean())).thenReturn(paper);
            when(versions.selectOne(any(), anyBoolean())).thenReturn(new GsExamPaperVersion());
            assertThrows(ServiceException.class, () -> gate.requirePassed(v));
            v.setAuthStatus(GsVisitorConstants.AUTH_VERIFIED);
            assertDoesNotThrow(() -> gate.requirePassed(v));
            v.setAuthStatus(GsVisitorConstants.AUTH_REJECTED);
            assertThrows(ServiceException.class, () -> gate.requirePassed(v));
            v.setExamPassedTime(new Date());
            assertDoesNotThrow(() -> gate.requirePassed(v));
        }
    }

    private static GsExamAttempt submitted(long visitor, int no, boolean passed, String wrong) {
        GsExamAttempt a = new GsExamAttempt();
        a.setVisitorId(visitor);
        a.setAttemptNo(no);
        a.setPassed(passed);
        a.setWrongKeys(wrong);
        return a;
    }

    @Test
    void statsCountPeopleAndWrongAnswers() {
        String json = """
            [{"key":"q1","kind":"single","title":"一","options":[],"answer":["a"],"score":1,"analysis":""},
             {"key":"q2","kind":"single","title":"二","options":[],"answer":["a"],"score":1,"analysis":""}]""";
        GsExamStatsVo s = GsExamRecordService.summarize(3, ExamQuestions.read(json), List.of(
            submitted(1, 1, false, "[\"q2\"]"), submitted(1, 2, true, "[]"),
            submitted(2, 1, true, "[]"), submitted(3, 1, false, "[\"q1\",\"q2\"]")));
        assertEquals(3, s.visitorCount());
        assertEquals(2, s.passedCount());
        assertEquals(1, s.firstPassCount());
        assertEquals(4, s.submitCount());
        assertEquals(List.of(1, 2), s.questions().stream().map(GsExamStatsVo.Question::wrongCount).toList());
    }
}
