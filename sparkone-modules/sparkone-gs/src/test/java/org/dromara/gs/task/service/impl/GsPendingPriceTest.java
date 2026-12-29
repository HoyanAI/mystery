package org.dromara.gs.task.service.impl;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import net.sf.jsqlparser.expression.StringValue;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.controller.GsTaskController;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.domain.bo.GsTaskBo;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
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
class GsPendingPriceTest {
    @Mock private GsTaskMapper tasks;
    @InjectMocks private GsTaskServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsTask.class);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @SuppressWarnings("unchecked")
    void countAndPageUseSameActionableTasksInCurrentBrand(boolean superAdmin) {
        try (var tenant = mockStatic(TenantHelper.class);
             var login = mockStatic(LoginHelper.class);
             var permissions = mockStatic(StpUtil.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            login.when(LoginHelper::getUserId).thenReturn(42L);
            login.when(LoginHelper::isSuperAdmin).thenReturn(superAdmin);
            GsTaskBo bo = new GsTaskBo();
            bo.setProjectId(21L);
            bo.setRoundId(31L);
            bo.setCity("杭州");
            bo.setRegion("华东");
            bo.setStoreCode("HZ");
            bo.setKeyword(" 长宁_10% ");
            bo.setStatus(GsTaskStatus.UNASSIGNED);
            when(tasks.selectCount(any())).thenReturn(13L);
            when(tasks.selectPage(any(), any())).thenReturn(new Page<GsTask>(2, 10, 13));
            assertEquals(13L, service.pendingPriceCount(bo));
            bo.setPendingPriceApproval(true);
            assertEquals(13L, service.selectPage(bo, new PageQuery(10, 2)).getTotal());
            permissions.verify(() -> StpUtil.checkPermission("gs:task:priceApprove"));

            ArgumentCaptor<LambdaQueryWrapper<GsTask>> filter = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
            verify(tasks).selectCount(filter.capture());
            var count = filter.getValue();
            verify(tasks).selectPage(any(), filter.capture());
            var page = filter.getValue();
            String where = count.getSqlSegment();
            assertEquals(where, page.getSqlSegment().split(" ORDER BY ")[0]);
            assertEquals(count.getParamNameValuePairs(), page.getParamNameValuePairs());
            assertTrue(where.contains("status NOT IN") && where.contains("EXISTS"), where);
            assertTrue(where.contains("AND (store_name LIKE") && where.contains(" OR store_code LIKE"), where);
            assertEquals(2, Collections.frequency(count.getParamNameValuePairs().values(), "%长宁\\_10\\%%"));
            assertTrue(where.contains("pa.task_id = gs_task.task_id"), where);
            assertEquals(!superAdmin, where.contains("pa.applicant <>"), where);
            assertEquals(!superAdmin, count.getParamNameValuePairs().containsValue(42L));
            assertTrue(count.getParamNameValuePairs().values().containsAll(List.of(21L, 31L, "杭州", "华东",
                "%HZ%", GsTaskStatus.UNASSIGNED, GsTaskStatus.RELEASED, GsTaskStatus.CANCELLED, "pending")));

            var interceptor = new TenantLineInnerInterceptor(() -> new StringValue("123456"));
            String sql = interceptor.parserSingle("select count(*) from gs_task where "
                + where.replaceAll("#\\{[^}]+}", "?"), null);
            assertTrue(sql.contains("pa.tenant_id = '123456'"), sql);
            assertEquals(2, sql.split("tenant_id = '123456'", -1).length - 1, sql);
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void blankKeywordDoesNotFilterOrdinaryTaskPage(String keyword) {
        try (var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            when(tasks.selectPage(any(), any())).thenAnswer(call -> {
                Page<GsTask> page = call.getArgument(0);
                assertEquals(2, page.getCurrent());
                assertEquals(10, page.getSize());
                LambdaQueryWrapper<GsTask> filter = call.getArgument(1);
                String sql = filter.getSqlSegment();
                assertTrue(sql.contains("project_id =") && sql.contains("round_id ="), sql);
                assertFalse(sql.contains("store_name") || sql.contains("store_code"), sql);
                return page.setTotal(13);
            });
            GsTaskBo bo = new GsTaskBo();
            bo.setProjectId(21L);
            bo.setRoundId(31L);
            bo.setKeyword(keyword);
            assertEquals(13L, service.selectPage(bo, new PageQuery(10, 2)).getTotal());
        }
    }

    @Test
    void ordinaryListNeedsNoApprovalPermissionButPendingFilterAndCountDo() throws NoSuchMethodException {
        var count = GsTaskController.class.getMethod("pendingPriceCount", GsTaskBo.class)
            .getAnnotation(SaCheckPermission.class);
        assertEquals(SaMode.AND, count.mode());
        assertArrayEquals(new String[]{"gs:task:list", "gs:task:priceApprove"}, count.value());
        try (var tenant = mockStatic(TenantHelper.class); var permissions = mockStatic(StpUtil.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            permissions.when(() -> StpUtil.checkPermission("gs:task:priceApprove"))
                .thenThrow(new ServiceException("无调价审批权限"));
            when(tasks.selectPage(any(), any())).thenReturn(new Page<GsTask>());
            GsTaskBo bo = new GsTaskBo();
            service.selectPage(bo, new PageQuery(10, 1));
            bo.setPendingPriceApproval(true);
            assertThrows(ServiceException.class, () -> service.selectPage(bo, new PageQuery(10, 1)));
            verify(tasks).selectPage(any(), argThat(query -> !query.getSqlSegment().contains("gs_price_adjust")));
        }
    }

    @Test
    void requiresBrandBeforeReadingEitherResult() {
        try (var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("000000");
            GsTaskBo bo = new GsTaskBo();
            bo.setPendingPriceApproval(true);
            assertThrows(ServiceException.class, () -> service.pendingPriceCount(bo));
            assertThrows(ServiceException.class, () -> service.selectPage(bo, new PageQuery(10, 1)));
            verifyNoInteractions(tasks);
        }
    }
}
