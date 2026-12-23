package org.dromara.gs.review.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.review.domain.GsReportVersion;
import org.dromara.gs.review.domain.GsSettlementItem;
import org.dromara.gs.review.mapper.GsReportVersionMapper;
import org.dromara.gs.review.mapper.GsSettlementItemMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 放行：报告版本与结算条目、缺判定拒绝、重复放行不重复生成
 */
@Tag("dev")
@Tag("prod")
class GsReleaseServiceTest {

    private static final String SCHEMA = """
        [{"type":"gsModule","field":"m_1","title":"模块","children":[
          {"type":"radio","field":"q_a","title":"A","options":[{"label":"是","value":"o1","score":10},{"label":"否","value":"o2","score":0}],
           "gs":{"kind":"single","score":10,"required":true,"scoreSource":"visitor"}},
          {"type":"input","field":"q_b","title":"B","gs":{"kind":"text","score":10,"required":true,"scoreSource":"ai"}},
          {"type":"input","field":"q_h","title":"H","gs":{"kind":"text","score":10,"required":true,"scoreSource":"ck","hiddenFromVisitor":true}}
        ]}]
        """;

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        for (Class<?> c : new Class<?>[] {GsTask.class, GsVisitor.class, GsReportVersion.class}) {
            com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, c);
        }
    }

    private final GsReviewData data = mock(GsReviewData.class);
    private final GsTaskMapper taskMapper = mock(GsTaskMapper.class);
    private final GsTaskTransitionService transition = mock(GsTaskTransitionService.class);
    private final GsReportVersionMapper reportMapper = mock(GsReportVersionMapper.class);
    private final GsSettlementItemMapper settlementMapper = mock(GsSettlementItemMapper.class);
    private final GsVisitorMapper visitorMapper = mock(GsVisitorMapper.class);
    private GsReleaseService service;

    private final List<GsAnswerItem> items = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new GsReleaseService(data, taskMapper, transition, new GsReportVersionWriter(data, reportMapper), settlementMapper, visitorMapper,
            mock(PlatformTransactionManager.class));
        GsRound round = new GsRound();
        round.setRoundId(5L);
        when(data.roundOf(any())).thenReturn(round);
        GsAnswerSheet sheet = new GsAnswerSheet();
        sheet.setSheetId(9L);
        sheet.setFirstSubmitTime(new Date());
        when(data.sheetOf(any())).thenReturn(sheet);
        when(data.version(7L)).thenReturn(new GsReviewData.VersionInfo(7L,
            QuestionnaireSchemaParser.parse(QuestionnaireJson.read(SCHEMA)), "pass_rate"));
        when(data.itemsBySheet(any())).thenAnswer(inv -> Map.of(9L, items));
        items.add(item("q_a", GsAnswerLayer.VISITOR, "\"o1\"", null));
        items.add(item("q_b", GsAnswerLayer.AI, "{\"judged\":8}", "ok"));
        items.add(item("q_h", GsAnswerLayer.CK, "{\"judged\":5}", null));
    }

    private static GsAnswerItem item(String key, String layer, String json, String judgeStatus) {
        GsAnswerItem it = new GsAnswerItem();
        it.setQuestionKey(key);
        it.setLayer(layer);
        it.setValue(json);
        it.setJudgeStatus(judgeStatus);
        it.setUpdateTime(new Date());
        return it;
    }

    private static GsTask qcTask() {
        GsTask t = new GsTask();
        t.setTaskId(100L);
        t.setTenantId("100001");
        t.setRoundId(5L);
        t.setVersionId(7L);
        t.setVisitorId(33L);
        t.setStatus(GsTaskStatus.QC);
        t.setCurrentStep("qc");
        t.setFinalPrice(new BigDecimal("188.50"));
        return t;
    }

    @Test
    void releaseCreatesReportSettlementAndCountsVisitor() {
        service.releaseLocked(qcTask(), false);
        ArgumentCaptor<GsReportVersion> report = ArgumentCaptor.forClass(GsReportVersion.class);
        verify(reportMapper).insert(report.capture());
        assertEquals(1, report.getValue().getVersionNo());
        assertEquals("release", report.getValue().getSource());
        assertEquals(7L, report.getValue().getVersionId());
        // (10 + 8) / 20
        assertEquals(0, new BigDecimal("90").compareTo(report.getValue().getTotal()));
        assertEquals("pass_rate", report.getValue().getScoreMode());
        assertTrue(report.getValue().getAnswers().contains("q_h"));
        ArgumentCaptor<GsSettlementItem> st = ArgumentCaptor.forClass(GsSettlementItem.class);
        verify(settlementMapper).insert(st.capture());
        assertEquals(0, new BigDecimal("188.50").compareTo(st.getValue().getAmount()));
        assertEquals(33L, st.getValue().getVisitorId());
        assertEquals(100L, st.getValue().getTaskId());
        assertEquals(5L, st.getValue().getRoundId());
        verify(transition).moveReview(any(GsTask.class), eq(GsTaskStatus.RELEASED), isNull(), isNull(), any(Date.class),
            eq("release"), isNull());
        verify(visitorMapper).update(isNull(), any());
    }

    @Test
    void nextVersionNumberFollowsExisting() {
        GsReportVersion old = new GsReportVersion();
        old.setVersionNo(3);
        when(reportMapper.selectList(any())).thenReturn(List.of(old));
        service.releaseLocked(qcTask(), false);
        ArgumentCaptor<GsReportVersion> report = ArgumentCaptor.forClass(GsReportVersion.class);
        verify(reportMapper).insert(report.capture());
        assertEquals(4, report.getValue().getVersionNo());
    }

    @Test
    void missingJudgementBlocksReleaseAndWritesNothing() {
        items.removeIf(i -> "q_h".equals(i.getQuestionKey()));
        ServiceException e = assertThrows(ServiceException.class, () -> service.releaseLocked(qcTask(), false));
        assertTrue(e.getMessage().contains("H"), e.getMessage());
        verify(reportMapper, never()).insert(any(GsReportVersion.class));
        verify(settlementMapper, never()).insert(any(GsSettlementItem.class));
        verify(transition, never()).moveReview(any(), anyString(), any(), any(), any(), anyString(), any());
    }

    @Test
    void missingFinalPriceBlocksRelease() {
        GsTask t = qcTask();
        t.setFinalPrice(null);
        ServiceException e = assertThrows(ServiceException.class, () -> service.releaseLocked(t, false));
        assertEquals("任务没有最终单价，不能放行", e.getMessage());
        verify(reportMapper, never()).insert(any(GsReportVersion.class));
        verify(settlementMapper, never()).insert(any(GsSettlementItem.class));
        verify(transition, never()).moveReview(any(), anyString(), any(), any(), any(), anyString(), any());
    }

    @Test
    void failedAiWithoutCkBlocksRelease() {
        items.removeIf(i -> "q_b".equals(i.getQuestionKey()));
        items.add(item("q_b", GsAnswerLayer.AI, "{}", "failed"));
        assertThrows(ServiceException.class, () -> service.releaseLocked(qcTask(), false));
        verify(reportMapper, never()).insert(any(GsReportVersion.class));
    }

    @Test
    void alreadyReleasedTaskIsRejectedWithoutDuplicates() {
        GsTask t = qcTask();
        t.setStatus(GsTaskStatus.RELEASED);
        ServiceException e = assertThrows(ServiceException.class, () -> service.releaseLocked(t, false));
        assertTrue(e.getMessage().contains("已放行"));
        verify(reportMapper, never()).insert(any(GsReportVersion.class));
        verify(settlementMapper, never()).insert(any(GsSettlementItem.class));
        verify(visitorMapper, never()).update(any(), any());
    }

    @Test
    void notQcStepCannotRelease() {
        GsTask t = qcTask();
        t.setStatus(GsTaskStatus.SCORING);
        assertThrows(ServiceException.class, () -> service.releaseLocked(t, false));
        GsTask atFirstStep = qcTask();
        atFirstStep.setCurrentStep("ck");
        assertThrows(ServiceException.class, () -> service.releaseLocked(atFirstStep, false));
        verify(reportMapper, never()).insert(any(GsReportVersion.class));
    }

    @Test
    void batchSkipsSampledAndNonQcTasks() {
        GsTask sampled = qcTask();
        sampled.setQcSampled(true);
        when(data.lockTask(100L)).thenReturn(sampled);
        assertFalse(service.releaseOneUnsampled(100L));
        GsTask scoring = qcTask();
        scoring.setStatus(GsTaskStatus.SCORING);
        when(data.lockTask(101L)).thenReturn(scoring);
        assertFalse(service.releaseOneUnsampled(101L));
        verify(reportMapper, never()).insert(any(GsReportVersion.class));

        GsTask unsampled = qcTask();
        unsampled.setQcSampled(false);
        when(data.lockTask(102L)).thenReturn(unsampled);
        assertTrue(service.releaseOneUnsampled(102L));
        verify(reportMapper).insert(any(GsReportVersion.class));
    }
}
