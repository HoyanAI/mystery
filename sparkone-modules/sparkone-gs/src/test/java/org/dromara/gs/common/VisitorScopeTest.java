package org.dromara.gs.common;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.dromara.common.core.enums.UserType;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 访问员端查询入口（06 方案 G3）：只有访问员能用，并且自动带上本人条件
 */
@Tag("dev")
@Tag("prod")
class VisitorScopeTest {

    @org.junit.jupiter.api.BeforeAll
    static void initTableInfo() {
        // Lambda 条件要先有实体的表信息
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
            new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
            GsVisitor.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listOwnedAddsCurrentVisitorConditionAndIgnoresTenant() {
        BaseMapper<GsVisitor> mapper = mock(BaseMapper.class);
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class);
             MockedStatic<TenantHelper> tenant = mockStatic(TenantHelper.class)) {
            login.when(LoginHelper::isLogin).thenReturn(true);
            login.when(LoginHelper::getUserType).thenReturn(UserType.VISITOR);
            login.when(LoginHelper::getUserId).thenReturn(42L);
            tenant.when(() -> TenantHelper.ignore(any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(0)).get());

            VisitorScope.listOwned(mapper, new LambdaQueryWrapper<>(), GsVisitor::getVisitorId);

            ArgumentCaptor<LambdaQueryWrapper<GsVisitor>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
            verify(mapper).selectList(captor.capture());
            LambdaQueryWrapper<GsVisitor> used = captor.getValue();
            assertTrue(used.getSqlSegment().contains("visitor_id"), used.getSqlSegment());
            assertEquals(42L, used.getParamNameValuePairs().values().iterator().next());
            tenant.verify(() -> TenantHelper.ignore(any(Supplier.class)));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void backOfficeUsersCannotUseVisitorScope() {
        BaseMapper<GsVisitor> mapper = mock(BaseMapper.class);
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::isLogin).thenReturn(true);
            login.when(LoginHelper::getUserType).thenReturn(UserType.SYS_USER);
            assertThrows(ServiceException.class,
                () -> VisitorScope.listOwned(mapper, new LambdaQueryWrapper<>(), GsVisitor::getVisitorId));
            assertThrows(ServiceException.class, () -> VisitorScope.crossTenant(() -> 1));
            verify(mapper, never()).selectList(any(LambdaQueryWrapper.class));

            login.when(LoginHelper::isLogin).thenReturn(false);
            assertThrows(ServiceException.class, VisitorScope::requireVisitorId);
        }
    }
}
