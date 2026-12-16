package org.dromara.gs.dispatch.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * “N 个月内做过本项目”的重复限制判断
 */
@Tag("dev")
@Tag("prod")
class GsRepeatRuleTest {

    private static Date at(int year, int month, int day) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day, 12, 0, 0);
        return c.getTime();
    }

    @Test
    void cutoffIsMonthsBeforeNow() {
        assertEquals(at(2026, 6, 14), GsRepeatRule.cutoff(at(2026, 12, 14), 6));
        assertEquals(at(2025, 12, 14), GsRepeatRule.cutoff(at(2026, 12, 14), 12));
    }

    @Test
    void zeroOrNegativeMeansNoLimit() {
        assertNull(GsRepeatRule.cutoff(new Date(), 0));
        assertFalse(GsRepeatRule.blocked(0, true));
        assertFalse(GsRepeatRule.blocked(-1, true));
    }

    @Test
    void blockedOnlyWhenLimitedAndAssignmentInWindow() {
        assertTrue(GsRepeatRule.blocked(6, true));
        assertFalse(GsRepeatRule.blocked(6, false));
    }

    @Test
    void windowBoundaryIsInclusive() {
        Date cutoff = at(2026, 6, 14);
        assertTrue(GsRepeatRule.inWindow(cutoff, cutoff));
        assertTrue(GsRepeatRule.inWindow(new Date(cutoff.getTime() + 1_000), cutoff));
        assertFalse(GsRepeatRule.inWindow(new Date(cutoff.getTime() - 1_000), cutoff));
        assertFalse(GsRepeatRule.inWindow(null, cutoff));
        assertFalse(GsRepeatRule.inWindow(at(2026, 6, 15), null));
    }

    @Test
    void reasonMentionsMonths() {
        assertTrue(GsRepeatRule.reason(6).contains("6"));
    }

    @Test
    void checksAcrossRoundsForTheSameProjectAndVisitorAtInclusiveCutoff() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsTask.class);
        GsTaskMapper mapper = mock(GsTaskMapper.class);
        GsRepeatRule rule = new GsRepeatRule(mapper);
        GsTask target = new GsTask();
        target.setTaskId(10L);
        target.setProjectId(20L);
        target.setRoundId(30L);
        GsTask earlier = new GsTask();
        earlier.setVisitorId(40L);
        earlier.setRoundId(31L);
        GsRound round = new GsRound();
        round.setConfigSnapshot("{\"repeatLimitMonths\": 6}");
        when(mapper.selectList(any())).thenAnswer(invocation -> {
            LambdaQueryWrapper<GsTask> query = invocation.getArgument(0);
            String sql = query.getSqlSegment();
            assertTrue(sql.contains("project_id ="));
            assertTrue(sql.contains("task_id <>"));
            assertTrue(sql.contains("visitor_id IN"));
            assertTrue(sql.contains("status IN"));
            assertTrue(sql.contains("assigned_time >="));
            assertFalse(sql.contains("round_id"));
            Set<?> params = Set.copyOf(query.getParamNameValuePairs().values());
            assertTrue(params.containsAll(List.of(20L, 10L, 40L, at(2026, 6, 14))));
            assertTrue(params.containsAll(GsRepeatRule.COUNTED_STATUSES));
            assertFalse(params.contains(GsTaskStatus.CANCELLED));
            assertFalse(params.contains(GsTaskStatus.UNASSIGNED));
            return List.of(earlier);
        });

        ServiceException error = assertThrows(ServiceException.class,
            () -> rule.requireEligible(target, round, 40L, at(2026, 12, 14)));
        assertEquals(GsRepeatRule.reason(6), error.getMessage());
    }

    @Test
    void noLimitSkipsAssignmentQueryAndMissingSnapshotUsesDefault() {
        GsTaskMapper mapper = mock(GsTaskMapper.class);
        GsRepeatRule rule = new GsRepeatRule(mapper);
        GsRound round = new GsRound();
        round.setConfigSnapshot("{\"repeatLimitMonths\": 0}");
        rule.requireEligible(new GsTask(), round, 40L, at(2026, 12, 14));
        verifyNoInteractions(mapper);

        round.setConfigSnapshot("{}");
        assertEquals(6, GsRepeatRule.monthsOf(round));
    }

    @Test
    void differentRoundsAndStoresInTheSameProjectUseTheSameAssignmentLock() {
        GsTaskMapper mapper = mock(GsTaskMapper.class);
        GsRepeatRule rule = new GsRepeatRule(mapper);
        GsTask task = new GsTask();
        task.setProjectId(20L);
        task.setRoundId(30L);
        task.setStoreId(50L);
        rule.lockAssignment("brand", task, 40L);
        task.setRoundId(31L);
        task.setStoreId(51L);
        rule.lockAssignment("brand", task, 40L);
        rule.lockAssignment("brand", task, 41L);
        rule.lockAssignment("otherBrand", task, 40L);
        verify(mapper, times(2)).lockProjectAssignment("brand:20:40");
        verify(mapper).lockProjectAssignment("brand:20:41");
        verify(mapper).lockProjectAssignment("otherBrand:20:40");
    }
}
