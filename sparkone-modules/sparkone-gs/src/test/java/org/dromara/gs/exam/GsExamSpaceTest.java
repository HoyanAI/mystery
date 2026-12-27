package org.dromara.gs.exam;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.common.GsStaffGuard;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;

/**
 * 两种归属的权限与租户边界
 */
@Tag("dev")
@Tag("prod")
class GsExamSpaceTest {

    @Test
    @SuppressWarnings("unchecked")
    void globalRunsInDefaultTenantForInternalStaff() {
        try (var stp = mockStatic(StpUtil.class); var staff = mockStatic(GsStaffGuard.class); var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(() -> TenantHelper.dynamic(eq("000000"), any(Supplier.class)))
                .thenAnswer(i -> ((Supplier<Object>) i.getArgument(1)).get());
            assertEquals("ok", GsExamSpace.GLOBAL.run(GsExamSpace.EDIT, () -> "ok"));
            stp.verify(() -> StpUtil.checkPermission("gs:examGlobal:edit"));
            staff.verify(GsStaffGuard::requireInternalStaff);
        }
    }

    @Test
    void globalRejectsBrandUsersBeforeRunning() {
        try (var stp = mockStatic(StpUtil.class); var staff = mockStatic(GsStaffGuard.class)) {
            staff.when(GsStaffGuard::requireInternalStaff).thenThrow(new ServiceException("仅内部员工可以操作"));
            assertThrows(ServiceException.class, () -> GsExamSpace.GLOBAL.run(GsExamSpace.LIST, () -> fail("不应执行")));
        }
    }

    @Test
    void projectPermissionDoesNotOpenGlobalPaper() {
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.checkPermission("gs:examGlobal:list")).thenThrow(new NotPermissionException("gs:examGlobal:list"));
            assertThrows(NotPermissionException.class, () -> GsExamSpace.GLOBAL.run(GsExamSpace.LIST, () -> fail("不应执行")));
        }
    }

    @Test
    void projectNeedsBrandTenant() {
        try (var stp = mockStatic(StpUtil.class); var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("000000");
            assertThrows(ServiceException.class, () -> GsExamSpace.PROJECT.run(GsExamSpace.LIST, () -> fail("不应执行")));
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            assertEquals(1, GsExamSpace.PROJECT.run(GsExamSpace.LIST, () -> 1));
        }
    }

    @Test
    void unknownScopeIsRejected() {
        assertThrows(ServiceException.class, () -> GsExamSpace.of("other"));
    }
}
