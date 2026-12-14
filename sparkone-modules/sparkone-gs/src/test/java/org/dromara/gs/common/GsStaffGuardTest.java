package org.dromara.gs.common;

import org.dromara.common.core.enums.UserType;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mockStatic;

@Tag("dev")
@Tag("prod")
class GsStaffGuardTest {

    @Test
    void onlyDefaultTenantSysUserPasses() {
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::getUserType).thenReturn(UserType.SYS_USER);
            login.when(LoginHelper::getTenantId).thenReturn("000000");
            assertDoesNotThrow(GsStaffGuard::requireInternalStaff);

            login.when(LoginHelper::getTenantId).thenReturn("123456");
            assertEquals("仅内部员工可以操作",
                assertThrows(ServiceException.class, GsStaffGuard::requireInternalStaff).getMessage());

            login.when(LoginHelper::getTenantId).thenReturn(null);
            assertThrows(ServiceException.class, GsStaffGuard::requireInternalStaff);

            login.when(LoginHelper::getUserType).thenReturn(UserType.VISITOR);
            login.when(LoginHelper::getTenantId).thenReturn("000000");
            assertThrows(ServiceException.class, GsStaffGuard::requireInternalStaff);
        }
    }

    @Test
    void notLoggedInRejected() {
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::getUserType).thenThrow(new RuntimeException("未登录"));
            assertThrows(ServiceException.class, GsStaffGuard::requireInternalStaff);
        }
    }
}
