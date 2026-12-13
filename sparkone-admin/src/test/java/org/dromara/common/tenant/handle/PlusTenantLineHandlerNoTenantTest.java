package org.dromara.common.tenant.handle;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.common.tenant.properties.TenantProperties;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

/**
 * 已登录却没有租户（访问员）时，直接查租户级表一律拒绝（06 方案 G2）
 */
@Tag("dev")
@Tag("prod")
class PlusTenantLineHandlerNoTenantTest {

    private static PlusTenantLineHandler handler() {
        TenantProperties properties = new TenantProperties();
        properties.setExcludes(List.of("sys_menu", "gs_visitor"));
        return new PlusTenantLineHandler(properties);
    }

    @Test
    void loggedInWithoutTenantIsRejectedOnTenantTables() {
        try (MockedStatic<TenantHelper> tenant = mockStatic(TenantHelper.class);
             MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn(null);
            login.when(LoginHelper::isLogin).thenReturn(true);
            assertThrows(ServiceException.class, () -> handler().ignoreTable("sys_user"));
            assertThrows(ServiceException.class, () -> handler().ignoreTable("gs_store"));
            // 平台级表照常放行
            assertTrue(handler().ignoreTable("gs_visitor"));
            assertTrue(handler().ignoreTable("SYS_MENU"));
        }
    }

    @Test
    void anonymousAndTenantRequestsKeepOldBehaviour() {
        try (MockedStatic<TenantHelper> tenant = mockStatic(TenantHelper.class);
             MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            // 未登录、没有租户（登录、注册等匿名接口，后台任务）：不过滤
            tenant.when(TenantHelper::getTenantId).thenReturn(null);
            login.when(LoginHelper::isLogin).thenReturn(false);
            assertTrue(handler().ignoreTable("sys_user"));
            // 有租户：只有排除表不过滤
            tenant.when(TenantHelper::getTenantId).thenReturn("000000");
            login.when(LoginHelper::isLogin).thenReturn(true);
            assertFalse(handler().ignoreTable("sys_user"));
            assertTrue(handler().ignoreTable("gs_visitor"));
        }
    }
}
