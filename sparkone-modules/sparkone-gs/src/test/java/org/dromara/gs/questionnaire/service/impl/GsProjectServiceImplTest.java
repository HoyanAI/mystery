package org.dromara.gs.questionnaire.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.questionnaire.domain.bo.GsProjectBo;
import org.dromara.gs.questionnaire.domain.vo.GsProjectVo;
import org.dromara.gs.questionnaire.mapper.GsProjectMapper;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireMapper;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Tag("dev")
class GsProjectServiceImplTest {

    private final GsProjectMapper projects = mock(GsProjectMapper.class);
    private final GsRoundMapper rounds = mock(GsRoundMapper.class);
    private final GsTaskMapper tasks = mock(GsTaskMapper.class);
    private final GsProjectServiceImpl service = new GsProjectServiceImpl(
        projects, mock(GsQuestionnaireMapper.class), rounds, tasks);

    @Test
    void aggregatesOnlyCurrentPageAndIncludesCancelledTasksInTotal() {
        GsProjectVo active = project(11L);
        GsProjectVo empty = project(12L);
        mockPage(active, empty);
        when(rounds.selectMaps(any())).thenAnswer(invocation -> {
            QueryWrapper<?> query = invocation.getArgument(0);
            assertTrue(query.getSqlSegment().contains("GROUP BY project_id"));
            assertTrue(query.getParamNameValuePairs().containsValue(GsRoundStatus.RUNNING));
            assertPageIds(query);
            return List.of(Map.of("project_id", 11L, "cnt", 2L));
        });
        when(tasks.selectMaps(any())).thenAnswer(invocation -> {
            QueryWrapper<?> query = invocation.getArgument(0);
            assertTrue(query.getSqlSegment().contains("GROUP BY project_id,status"));
            assertPageIds(query);
            return List.of(
                Map.of("project_id", 11L, "status", GsTaskStatus.RELEASED, "cnt", 3L),
                Map.of("project_id", 11L, "status", GsTaskStatus.CANCELLED, "cnt", 1L),
                Map.of("project_id", 11L, "status", GsTaskStatus.DOING, "cnt", 2L));
        });

        try (var guard = mockStatic(GsTenantGuard.class); var perms = mockStatic(StpUtil.class)) {
            perms.when(() -> StpUtil.hasPermission("gs:round:list")).thenReturn(true);
            perms.when(() -> StpUtil.hasPermission("gs:task:list")).thenReturn(true);
            var result = service.selectPage(progressQuery(), new PageQuery(10, 2));
            assertEquals(25L, result.getTotal());
            assertEquals(2L, result.getRows().getFirst().getRunningRoundCount());
            assertEquals(3L, active.getReleasedTaskCount());
            assertEquals(6L, active.getTaskCount());
            assertEquals(0L, empty.getRunningRoundCount());
            assertEquals(0L, empty.getReleasedTaskCount());
            assertEquals(0L, empty.getTaskCount());
            verify(rounds).selectMaps(any());
            verify(tasks).selectMaps(any());
        }
    }

    @Test
    void taskPermissionDoesNotExposeRoundCounts() {
        GsProjectVo project = project(11L);
        mockPage(project);
        try (var guard = mockStatic(GsTenantGuard.class); var perms = mockStatic(StpUtil.class)) {
            perms.when(() -> StpUtil.hasPermission("gs:task:list")).thenReturn(true);
            service.selectPage(progressQuery(), new PageQuery(10, 2));
            assertNull(project.getRunningRoundCount());
            assertEquals(0L, project.getReleasedTaskCount());
            assertEquals(0L, project.getTaskCount());
            verifyNoInteractions(rounds);
        }
    }

    @Test
    void roundPermissionDoesNotExposeTaskCounts() {
        GsProjectVo project = project(11L);
        mockPage(project);
        try (var guard = mockStatic(GsTenantGuard.class); var perms = mockStatic(StpUtil.class)) {
            perms.when(() -> StpUtil.hasPermission("gs:round:list")).thenReturn(true);
            service.selectPage(progressQuery(), new PageQuery(10, 2));
            assertEquals(0L, project.getRunningRoundCount());
            assertNull(project.getReleasedTaskCount());
            assertNull(project.getTaskCount());
            verifyNoInteractions(tasks);
        }
    }

    @Test
    void defaultQueryAndEmptyPageSkipProgressQueries() {
        GsProjectVo project = project(11L);
        mockPage(project);
        try (var guard = mockStatic(GsTenantGuard.class); var perms = mockStatic(StpUtil.class)) {
            service.selectPage(new GsProjectBo(), new PageQuery(10, 2));
            mockPage();
            service.selectPage(progressQuery(), new PageQuery(10, 2));
            assertNull(project.getRunningRoundCount());
            assertNull(project.getTaskCount());
            perms.verifyNoInteractions();
            verifyNoInteractions(rounds, tasks);
        }
    }

    private void mockPage(GsProjectVo... rows) {
        Page<GsProjectVo> page = new Page<>(2, 10, 25);
        page.setRecords(List.of(rows));
        when(projects.selectVoPage(any(), any())).thenReturn(page);
    }

    private static GsProjectVo project(long id) {
        var project = new GsProjectVo();
        project.setProjectId(id);
        return project;
    }

    private static GsProjectBo progressQuery() {
        var bo = new GsProjectBo();
        bo.setIncludeProgress(true);
        return bo;
    }

    private static void assertPageIds(QueryWrapper<?> query) {
        assertTrue(query.getSqlSegment().contains("project_id IN"));
        assertTrue(query.getParamNameValuePairs().containsValue(11L));
        assertTrue(query.getParamNameValuePairs().containsValue(12L));
        assertFalse(query.getParamNameValuePairs().containsValue(13L));
    }
}
