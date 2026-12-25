package org.dromara.gs.task.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("dev")
@Tag("prod")
@ExtendWith(MockitoExtension.class)
class GsDispatchPageTest {
    @Mock private GsTaskMapper tasks;
    @Mock private GsRoundMapper rounds;
    @InjectMocks private GsTaskServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsTask.class);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void filtersByCityAndEitherStoreNameOrCodeBeforePaging(boolean onlyUnassigned) {
        GsRound round = new GsRound();
        round.setStatus(GsRoundStatus.RUNNING);
        when(rounds.selectById(30L)).thenReturn(round);
        when(tasks.selectPage(any(), any())).thenAnswer(call -> {
            Page<GsTask> page = call.getArgument(0);
            assertEquals(2, page.getCurrent());
            assertEquals(10, page.getSize());
            LambdaQueryWrapper<GsTask> query = call.getArgument(1);
            String sql = query.getSqlSegment();
            var params = query.getParamNameValuePairs().values();
            assertTrue(sql.contains("round_id ="), sql);
            assertEquals(onlyUnassigned, sql.contains("status ="), sql);
            assertEquals(onlyUnassigned, params.contains(GsTaskStatus.UNASSIGNED));
            assertTrue(sql.contains("city LIKE"), sql);
            assertTrue(sql.contains("AND (store_name LIKE") && sql.contains(" OR store_code LIKE"), sql);
            assertTrue(params.containsAll(List.of(30L, "%上海%")));
            assertEquals(2, Collections.frequency(params, "%长宁\\_10\\%%"));
            return page.setTotal(13);
        });
        try (var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            var page = service.selectDispatchPage(30L, onlyUnassigned, " 上海 ", " 长宁_10% ", new PageQuery(10, 2));
            assertEquals(13, page.getTotal());
        }
    }
}
