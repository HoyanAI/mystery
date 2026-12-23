package org.dromara.gs.questionnaire.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.answer.service.GsAppTaskAccess;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.questionnaire.domain.GsQuestionnaireVersion;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireVersionMapper;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Tag("dev")
@Tag("prod")
class GsPublicationRoundsTest {

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> type : List.of(GsQuestionnaireVersion.class, GsRound.class, GsTask.class, GsAnswerSheet.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), type);
        }
    }


    private static GsRound round(long id, String status) {
        GsRound r = new GsRound();
        r.setStatus(status);
        r.setRoundId(id);
        r.setVersionId(11L);
        r.setRoundName("轮次" + id);
        return r;
    }

    private static GsAnswerSheet sheet(long task, long visitor, int submitted) {
        GsAnswerSheet s = new GsAnswerSheet();
        s.setTaskId(task);
        s.setVisitorId(visitor);
        s.setSubmitCount(submitted);
        return s;
    }

    @Test
    void firstDraftProtectsWholeRoundAndResubmissionsAreCountedOnce() {
        GsRound r = round(1, GsRoundStatus.RUNNING);
        assertTrue(GsPublicationRounds.summarize(r, 1, List.of()).followsPublication());
        assertFalse(GsPublicationRounds.summarize(r, 1, List.of(sheet(1, 12, 0))).followsPublication());
        var summary = GsPublicationRounds.summarize(r, 1, List.of(sheet(1, 12, 2), sheet(2, 12, 1), sheet(3, 13, 0)));
        assertEquals(2, summary.startedCount());
        assertEquals(1, summary.submittedCount());
        assertFalse(summary.followsPublication());
        assertFalse(GsPublicationRounds.summarize(round(2, GsRoundStatus.CLOSING), 1, List.of()).followsPublication());
    }

    @Test
    void stalePageCannotWriteAnswersIntoAnotherVersion() {
        GsTask task = new GsTask();
        task.setVersionId(22L);
        assertDoesNotThrow(() -> GsAppTaskAccess.checkVersion(task, 22L));
        assertThrows(ServiceException.class, () -> GsAppTaskAccess.checkVersion(task, 11L));
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishingRechecksAfterPreviewAndOnlySwitchesTheUntouchedRound() {
        var versions = mock(GsQuestionnaireVersionMapper.class);
        var rounds = mock(GsRoundMapper.class);
        var tasks = mock(GsTaskMapper.class);
        var sheets = mock(GsAnswerSheetMapper.class);
        var audit = mock(GsAuditLogService.class);
        var service = new GsPublicationRounds(versions, rounds, tasks, sheets, audit);
        var v = new GsQuestionnaireVersion();
        v.setVersionId(11L);
        v.setVersionNo(1);
        when(versions.selectList(any())).thenReturn(List.of(v));
        when(rounds.selectList(any())).thenReturn(List.of(round(1, GsRoundStatus.RUNNING), round(2, GsRoundStatus.RUNNING)));
        GsTask a = new GsTask();
        a.setTaskId(101L);
        a.setRoundId(1L);
        GsTask b = new GsTask();
        b.setTaskId(102L);
        b.setRoundId(2L);
        when(tasks.selectList(any())).thenReturn(List.of(a, b));
        when(sheets.selectList(any())).thenReturn(List.of(), List.of(sheet(101, 7, 0)));
        when(rounds.update(isNull(), any(Wrapper.class))).thenReturn(1);
        assertTrue(service.preview(7L).rounds().stream().allMatch(r -> r.followsPublication()));
        verify(tasks, never()).update(isNull(), any(Wrapper.class));
        var result = service.apply(7L, 22L);
        assertFalse(result.rounds().get(0).followsPublication());
        assertTrue(result.rounds().get(1).followsPublication());
        verify(tasks).update(isNull(), any(Wrapper.class));
        verify(audit).record(eq("round"), eq(2L), eq("switch_version"), any(), any(), any());
        verifyNoMoreInteractions(audit);
    }
}
