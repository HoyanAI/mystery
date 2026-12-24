package org.dromara.gs.task.service.impl;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.task.domain.GsPriceAdjust;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mockStatic;

/**
 * 只有平台超管可以审批自己提交的调价
 */
@Tag("dev")
@Tag("prod")
class GsTaskSelfApproveTest {

    @Test
    void onlyPlatformSuperAdminCanDecideOwnAdjust() {
        GsPriceAdjust adj = new GsPriceAdjust();
        adj.setApplicant(7L);
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::getUserId).thenReturn(7L);
            assertEquals("不能审批自己提交的调价",
                assertThrows(ServiceException.class, () -> GsTaskServiceImpl.checkPriceApprover(adj)).getMessage());
            login.when(LoginHelper::isTenantAdmin).thenReturn(true);
            assertThrows(ServiceException.class, () -> GsTaskServiceImpl.checkPriceApprover(adj));
            login.when(LoginHelper::getUserId).thenReturn(8L);
            assertDoesNotThrow(() -> GsTaskServiceImpl.checkPriceApprover(adj));
            login.when(LoginHelper::getUserId).thenReturn(7L);
            login.when(LoginHelper::isSuperAdmin).thenReturn(true);
            assertDoesNotThrow(() -> GsTaskServiceImpl.checkPriceApprover(adj));
        }
    }
}
