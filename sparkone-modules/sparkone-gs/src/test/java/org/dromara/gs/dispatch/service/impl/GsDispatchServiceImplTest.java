package org.dromara.gs.dispatch.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.dispatch.service.GsRepeatRule;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.dromara.gs.invitation.service.GsInvitationService;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskOpenService;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Tag("dev")
@Tag("prod")
class GsDispatchServiceImplTest {

    @Test
    void escapeLikeEscapesWildcardsAndBackslash() {
        assertEquals("a\\%b\\_c\\\\d", GsDispatchServiceImpl.escapeLike("a%b_c\\d"));
        assertEquals("张三", GsDispatchServiceImpl.escapeLike("张三"));
    }

    @Test
    void invitationHoursComeFromEachRoundAndLegacySnapshotUsesDefault() {
        GsRound oldRound = new GsRound();
        oldRound.setConfigSnapshot("{\"invitationExpireHours\":48,\"reminderHours\":20}");
        GsRound newRound = new GsRound();
        newRound.setConfigSnapshot("{\"invitationExpireHours\":24}");
        GsRound legacyRound = new GsRound();
        legacyRound.setConfigSnapshot("{\"reminderHours\":72}");
        assertEquals(48, GsDispatchServiceImpl.expireHours(oldRound));
        assertEquals(24, GsDispatchServiceImpl.expireHours(newRound));
        assertEquals(48, GsDispatchServiceImpl.expireHours(legacyRound));
        assertEquals(48, GsDispatchServiceImpl.expireHours(new GsRound()));

        newRound.setConfigSnapshot("{\"invitationExpireHours\":1}");
        assertEquals(1, GsDispatchServiceImpl.expireHours(newRound));
        newRound.setConfigSnapshot("{\"invitationExpireHours\":720}");
        assertEquals(720, GsDispatchServiceImpl.expireHours(newRound));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void selectRechecksAfterLocksAndDoesNotOpenOrNotifyOnRepeatOrReclaimedSheet(boolean reclaimedSheet) {
        GsTaskMapper tasks = mock(GsTaskMapper.class);
        GsRoundMapper rounds = mock(GsRoundMapper.class);
        GsVisitorMapper visitors = mock(GsVisitorMapper.class);
        GsInvitationMapper invitations = mock(GsInvitationMapper.class);
        GsAdmissionMapper admissions = mock(GsAdmissionMapper.class);
        GsInvitationService invitationService = mock(GsInvitationService.class);
        GsTaskOpenService openService = mock(GsTaskOpenService.class);
        GsAuditLogService audit = mock(GsAuditLogService.class);
        GsNotifyService notify = mock(GsNotifyService.class);
        GsAnswerSheetMapper sheets = mock(GsAnswerSheetMapper.class);
        GsDispatchServiceImpl service = new GsDispatchServiceImpl(tasks, rounds, visitors, invitations,
            admissions, new GsRepeatRule(tasks), sheets, invitationService, openService, audit, notify,
            mock(PlatformTransactionManager.class));
        GsInvitation accepted = new GsInvitation();
        accepted.setTaskId(10L);
        accepted.setRoundId(30L);
        accepted.setVisitorId(40L);
        accepted.setStatus(GsInvitationStatus.ACCEPTED);
        GsTask pending = new GsTask();
        pending.setTaskId(10L);
        pending.setProjectId(20L);
        pending.setRoundId(30L);
        pending.setStatus(GsTaskStatus.UNASSIGNED);
        GsTask existing = new GsTask();
        existing.setRoundId(31L);
        existing.setVisitorId(40L);
        GsVisitor visitor = new GsVisitor();
        visitor.setStatus(GsVisitorConstants.STATUS_NORMAL);
        when(invitationService.require(5L)).thenReturn(accepted);
        when(tasks.selectById(10L)).thenReturn(pending);
        when(tasks.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        when(tasks.selectList(any())).thenReturn(reclaimedSheet ? List.of() : List.of(existing));
        when(sheets.exists(any())).thenReturn(reclaimedSheet);
        when(visitors.selectById(40L)).thenReturn(visitor);

        try (var guard = mockStatic(GsTenantGuard.class)) {
            guard.when(GsTenantGuard::requireBrandTenant).thenReturn("brand");
            ServiceException error = assertThrows(ServiceException.class, () -> service.select(5L));
            assertEquals(reclaimedSheet ? "该访问员在此任务有已收回的补正答卷，请另派访问员" : GsRepeatRule.reason(6),
                error.getMessage());
        }

        var order = inOrder(tasks, admissions, invitationService);
        order.verify(invitationService).require(5L);
        order.verify(tasks).lockProjectAssignment("brand:20:40");
        order.verify(admissions).lockKey("30:40");
        order.verify(tasks).update(isNull(), any(LambdaUpdateWrapper.class));
        order.verify(tasks).selectList(any());
        order.verifyNoMoreInteractions();
        verifyNoInteractions(openService, audit, notify, invitations);
    }
}
