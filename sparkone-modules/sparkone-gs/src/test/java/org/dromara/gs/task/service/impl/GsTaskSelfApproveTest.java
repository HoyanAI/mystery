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
 * 调价审批：申请人不能审批自己提交的调价
 */
@Tag("dev")
@Tag("prod")
class GsTaskSelfApproveTest {

    @Test
    void applicantCannotDecideOwnAdjust() {
        GsPriceAdjust adj = new GsPriceAdjust();
        adj.setApplicant(7L);
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::getUserId).thenReturn(7L);
            assertEquals("不能审批自己提交的调价",
                assertThrows(ServiceException.class, () -> GsTaskServiceImpl.requireNotSelfApplied(adj)).getMessage());
            login.when(LoginHelper::getUserId).thenReturn(8L);
            assertDoesNotThrow(() -> GsTaskServiceImpl.requireNotSelfApplied(adj));
        }
    }
}
