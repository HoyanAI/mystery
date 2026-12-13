package org.dromara.gs.common;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mockStatic;

/**
 * 品牌租户检查：未切换到品牌租户时拒绝
 */
@Tag("dev")
@Tag("prod")
class GsTenantGuardTest {

    @Test
    void rejectsEmptyAndDefaultTenant() {
        try (MockedStatic<TenantHelper> tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn(null);
            assertEquals("请先切换到品牌租户", assertThrows(ServiceException.class, GsTenantGuard::requireBrandTenant).getMessage());
            tenant.when(TenantHelper::getTenantId).thenReturn("");
            assertThrows(ServiceException.class, GsTenantGuard::requireBrandTenant);
            tenant.when(TenantHelper::getTenantId).thenReturn("000000");
            assertThrows(ServiceException.class, GsTenantGuard::requireBrandTenant);
        }
    }

    @Test
    void returnsBrandTenantId() {
        try (MockedStatic<TenantHelper> tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            assertEquals("123456", GsTenantGuard.requireBrandTenant());
        }
    }
}
