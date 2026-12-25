package org.dromara.gs.invitation.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.dispatch.service.GsRepeatRule;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.dromara.system.mapper.SysTenantMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Tag("dev")
@Tag("prod")
class GsInvitationAppServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsInvitation.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsTask.class);
    }

    private final GsInvitationMapper invitations = mock(GsInvitationMapper.class);
    private final GsTaskMapper tasks = mock(GsTaskMapper.class);
    private final GsRoundMapper rounds = mock(GsRoundMapper.class);
    private final GsVisitorMapper visitors = mock(GsVisitorMapper.class);
    private final GsAuditLogService audit = mock(GsAuditLogService.class);
    private final PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
    private final GsInvitationAppServiceImpl service = new GsInvitationAppServiceImpl(
        invitations, tasks, rounds, visitors, mock(SysTenantMapper.class), audit, new GsRepeatRule(tasks), tx);

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void acceptingAnOwnedInvitationRechecksRoundAndProjectWithinItsBrand(boolean sameRound) {
        GsInvitation invitation = sentInvitation();
        GsTask task = new GsTask();
        task.setTaskId(10L);
        task.setProjectId(20L);
        task.setRoundId(30L);
        GsRound round = new GsRound();
        round.setConfigSnapshot(sameRound ? "{\"repeatLimitMonths\": 0}" : "{\"repeatLimitMonths\": 6}");
        GsVisitor visitor = new GsVisitor();
        visitor.setStatus(GsVisitorConstants.STATUS_NORMAL);
        GsTask previous = new GsTask();
        previous.setVisitorId(40L);
        previous.setRoundId(sameRound ? 30L : 31L);
        when(visitors.selectById(40L)).thenReturn(visitor);
        when(tasks.selectById(10L)).thenReturn(task);
        when(rounds.selectById(30L)).thenReturn(round);
        when(tasks.selectList(any())).thenReturn(List.of(previous));
        when(tasks.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        respondInBrand(invitation, () -> {
            ServiceException error = assertThrows(ServiceException.class, () -> service.accept(5L));
            assertEquals(sameRound ? GsRepeatRule.SAME_ROUND_REASON : GsRepeatRule.reason(6), error.getMessage());
        });

        var order = inOrder(tasks);
        order.verify(tasks).lockProjectAssignment("brand:20:40");
        order.verify(tasks).update(isNull(), any(LambdaUpdateWrapper.class));
        order.verify(tasks).selectList(any());
        verify(invitations, never()).update(isNull(), any(LambdaUpdateWrapper.class));
        verifyNoInteractions(audit);
    }

    @Test
    void acceptsEachStoreSeparatelyUntilFrontDeskConfirmsOne() {
        GsVisitor visitor = new GsVisitor();
        visitor.setStatus(GsVisitorConstants.STATUS_NORMAL);
        when(visitors.selectById(40L)).thenReturn(visitor);
        when(rounds.selectById(30L)).thenReturn(new GsRound());
        when(tasks.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        when(invitations.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        for (long id : List.of(5L, 6L)) {
            GsInvitation invitation = sentInvitation();
            invitation.setInvitationId(id);
            invitation.setTaskId(id + 5);
            GsTask task = new GsTask();
            task.setTaskId(invitation.getTaskId());
            task.setRoundId(30L);
            task.setProjectId(20L);
            when(tasks.selectById(task.getTaskId())).thenReturn(task);
            respondInBrand(invitation, () -> service.accept(id));
            verify(audit).record(eq(GsAuditLogService.BIZ_INVITATION), eq(id), eq(GsInvitationStatus.ACCEPTED),
                any(), any(), isNull());
        }
        verify(invitations, times(2)).update(isNull(), any(LambdaUpdateWrapper.class));
        // 每次接受只锁定待分配任务，不写入承接人。
        verify(tasks, times(2)).update(isNull(), argThat((LambdaUpdateWrapper<GsTask> update) ->
            "status = status".equals(update.getSqlSet())));
    }

    @Test
    void rejectingDoesNotRequireProjectEligibility() {
        GsInvitation invitation = sentInvitation();
        when(tasks.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        when(invitations.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        respondInBrand(invitation, () -> service.reject(5L));

        verify(invitations).update(isNull(), any(LambdaUpdateWrapper.class));
        verify(tasks, never()).lockProjectAssignment(any());
        verify(tasks, never()).selectList(any());
        verifyNoInteractions(visitors, rounds);
    }

    @Test
    void respondingToSomeoneElsesInvitationStopsBeforeTenantWrites() {
        try (var scope = mockStatic(VisitorScope.class);
             var tenant = mockStatic(TenantHelper.class)) {
            scope.when(VisitorScope::requireVisitorId).thenReturn(40L);
            ServiceException error = assertThrows(ServiceException.class, () -> service.accept(5L));
            assertEquals("邀请不存在", error.getMessage());
            tenant.verifyNoInteractions();
        }
        verifyNoInteractions(invitations, tasks, tx);
    }

    private GsInvitation sentInvitation() {
        GsInvitation invitation = new GsInvitation();
        invitation.setInvitationId(5L);
        invitation.setTenantId("brand");
        invitation.setTaskId(10L);
        invitation.setRoundId(30L);
        invitation.setVisitorId(40L);
        invitation.setStatus(GsInvitationStatus.SENT);
        invitation.setExpireTime(new Date(System.currentTimeMillis() + 60_000L));
        when(invitations.selectOne(any(), eq(false))).thenReturn(invitation);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        return invitation;
    }

    private void respondInBrand(GsInvitation invitation, Runnable action) {
        try (MockedStatic<VisitorScope> scope = mockStatic(VisitorScope.class);
             MockedStatic<TenantHelper> tenant = mockStatic(TenantHelper.class)) {
            scope.when(VisitorScope::requireVisitorId).thenReturn(40L);
            scope.when(() -> VisitorScope.oneOwned(eq(invitations), any(), any())).thenReturn(invitation);
            tenant.when(() -> TenantHelper.dynamic(eq("brand"), any(Runnable.class))).thenAnswer(call -> {
                call.<Runnable>getArgument(1).run();
                return null;
            });
            action.run();
            tenant.verify(() -> TenantHelper.dynamic(eq("brand"), any(Runnable.class)));
        }
    }
}
