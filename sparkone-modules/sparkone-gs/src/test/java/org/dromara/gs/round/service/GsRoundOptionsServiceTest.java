package org.dromara.gs.round.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.questionnaire.domain.GsProject;
import org.dromara.gs.questionnaire.mapper.GsProjectMapper;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.domain.vo.GsRoundOptionVo;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@Tag("dev")
@Tag("prod")
class GsRoundOptionsServiceTest {

    private final GsRoundMapper rounds = mock(GsRoundMapper.class);
    private final GsProjectMapper projects = mock(GsProjectMapper.class);
    private final GsRoundOptionsService service = new GsRoundOptionsService(rounds, projects);

    @BeforeAll
    static void initTableInfo() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, GsRound.class);
        TableInfoHelper.initTableInfo(assistant, GsProject.class);
    }

    @Test
    void dispatchAndReviewUseTheirOwnRoundStatusesAndKeepPagination() {
        GsRound round = new GsRound();
        round.setRoundId(7L);
        round.setRoundName("甲轮");
        when(rounds.selectPage(any(), any())).thenAnswer(invocation -> {
            Page<GsRound> page = invocation.getArgument(0);
            assertEquals(2, page.getCurrent());
            assertEquals(10, page.getSize());
            LambdaQueryWrapper<GsRound> query = invocation.getArgument(1);
            assertEquals("round_id,round_name", query.getSqlSelect());
            assertTrue(query.getSqlSegment().contains("round_name LIKE"));
            assertTrue(query.getParamNameValuePairs().containsValue(GsRoundStatus.RUNNING));
            boolean review = query.getParamNameValuePairs().containsValue("%审核%");
            assertEquals(review, query.getParamNameValuePairs().containsValue(GsRoundStatus.CLOSING));
            return page.setRecords(List.of(round)).setTotal(11);
        });

        try (var guard = mockStatic(GsTenantGuard.class)) {
            var dispatch = service.dispatchRounds("派店", new PageQuery(10, 2));
            assertEquals(11, dispatch.getTotal());
            assertEquals(List.of(new GsRoundOptionVo(7L, "甲轮")), dispatch.getRows());
            assertEquals(11, service.reviewRounds("审核", new PageQuery(10, 2)).getTotal());
        }
    }

    @Test
    void roundFilterRequiresExistingRoundsButCreateCanUseAnyEnabledProject() {
        when(projects.selectPage(any(), any())).thenAnswer(invocation -> {
            LambdaQueryWrapper<GsProject> query = invocation.getArgument(1);
            assertEquals("project_id,project_name", query.getSqlSelect());
            String sql = query.getSqlSegment();
            boolean filter = query.getParamNameValuePairs().containsValue("%筛选%");
            assertEquals(filter, sql.contains("from gs_round"));
            assertEquals(!filter, query.getParamNameValuePairs().containsValue("0"));
            assertFalse(sql.contains("筛选") || sql.contains("新建"));
            return invocation.getArgument(0);
        });
        try (var guard = mockStatic(GsTenantGuard.class)) {
            service.projects("筛选", true, new PageQuery(10, 1));
            service.projects("新建", false, new PageQuery(10, 1));
        }
    }
}
