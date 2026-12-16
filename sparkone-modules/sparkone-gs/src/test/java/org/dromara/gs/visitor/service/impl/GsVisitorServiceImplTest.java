package org.dromara.gs.visitor.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.gs.common.GsStaffGuard;
import org.dromara.gs.task.listener.GsVisitorDeactivatedListener;
import org.dromara.gs.task.listener.GsVisitorDeactivatedListener.PendingCleanup;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.dromara.gs.visitor.util.GsVisitorSessionUtil;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Tag("dev")
@Tag("prod")
class GsVisitorServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsVisitor.class);
    }

    private final GsVisitorMapper visitors = mock(GsVisitorMapper.class);
    private final GsVisitorDeactivatedListener cleanup = mock(GsVisitorDeactivatedListener.class);
    private final PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
    private final GsVisitorServiceImpl service =
        new GsVisitorServiceImpl(visitors, mock(ApplicationEventPublisher.class), cleanup, tx);

    @Test
    void pendingCorrectionsRequireConfirmationWithoutChangingStatus() {
        givenVisitor(GsVisitorConstants.STATUS_NORMAL);
        when(cleanup.countReturnedTasks(7L)).thenReturn(2L);
        try (var guard = mockStatic(GsStaffGuard.class);
             var session = mockStatic(GsVisitorSessionUtil.class)) {
            var result = service.changeStatus(7L, GsVisitorConstants.STATUS_DISABLED, false);
            assertTrue(result.confirmationRequired());
            assertEquals(2, result.returnedTaskCount());
            session.verifyNoInteractions();
        }
        verify(visitors, never()).update(any(), any());
        verify(cleanup, never()).withdrawAfterDisable(7L);
    }

    @Test
    void confirmedDisableCommitsBeforeCleanupAndReportsAnyRemainingItems() {
        givenVisitor(GsVisitorConstants.STATUS_NORMAL);
        when(visitors.update(any(), any())).thenReturn(1);
        when(cleanup.withdrawAfterDisable(7L)).thenReturn(new PendingCleanup(1, 2));
        try (var guard = mockStatic(GsStaffGuard.class);
             var session = mockStatic(GsVisitorSessionUtil.class)) {
            var result = service.changeStatus(7L, GsVisitorConstants.STATUS_DISABLED, true);
            assertFalse(result.confirmationRequired());
            assertEquals(1, result.remainingTaskCount());
            assertEquals(2, result.remainingInvitationCount());
            session.verify(() -> GsVisitorSessionUtil.logoutAfterCommit(7L));
        }
        var order = inOrder(visitors, tx, cleanup);
        order.verify(visitors).update(any(), any());
        order.verify(tx).commit(any());
        order.verify(cleanup).withdrawAfterDisable(7L);
    }

    @Test
    void retryForAlreadyDisabledAccountDoesNotUpdateStatusAndReportsUnknownCleanup() {
        givenVisitor(GsVisitorConstants.STATUS_DISABLED);
        when(cleanup.withdrawAfterDisable(7L)).thenThrow(new IllegalStateException("test cleanup failure"));
        try (var guard = mockStatic(GsStaffGuard.class);
             var session = mockStatic(GsVisitorSessionUtil.class)) {
            var result = service.changeStatus(7L, GsVisitorConstants.STATUS_DISABLED, true);
            assertTrue(result.cleanupCheckFailed());
            session.verifyNoInteractions();
        }
        verify(visitors, never()).update(any(), any());
    }

    @Test
    void enablingLeavesPreviousTasksAlone() {
        givenVisitor(GsVisitorConstants.STATUS_DISABLED);
        when(visitors.update(any(), any())).thenReturn(1);
        try (var guard = mockStatic(GsStaffGuard.class);
             var session = mockStatic(GsVisitorSessionUtil.class)) {
            var result = service.changeStatus(7L, GsVisitorConstants.STATUS_NORMAL, false);
            assertFalse(result.confirmationRequired());
            session.verifyNoInteractions();
        }
        verifyNoInteractions(cleanup);
    }

    private void givenVisitor(String status) {
        GsVisitor visitor = new GsVisitor();
        visitor.setStatus(status);
        when(visitors.selectById(7L)).thenReturn(visitor);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    }
}
