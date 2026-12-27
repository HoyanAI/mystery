package org.dromara.gs.dispatch.service.impl;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.dispatch.controller.GsDispatchController;
import org.dromara.gs.dispatch.domain.bo.GsBatchInviteBo;
import org.dromara.gs.dispatch.domain.bo.GsCandidateBo;
import org.dromara.gs.dispatch.domain.bo.GsInviteBo;
import org.dromara.gs.dispatch.domain.vo.GsBatchInviteResultVo;
import org.dromara.gs.dispatch.service.GsAdmissionService;
import org.dromara.gs.dispatch.service.GsRepeatRule;
import org.dromara.gs.exam.service.GsRoundExamService;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.dromara.gs.invitation.service.GsInvitationService;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskOpenService;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
class GsDispatchServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsTask.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsInvitation.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsVisitor.class);
    }

    @Test
    void escapeLikeEscapesWildcardsAndBackslash() {
        assertEquals("a\\%b\\_c\\\\d", GsDispatchServiceImpl.escapeLike("a%b_c\\d"));
        assertEquals("张三", GsDispatchServiceImpl.escapeLike("张三"));
    }

    @Test
    void candidateMobileIsVisibleOnlyWhenOperatorCanInviteForThisTask() {
        GsTaskMapper tasks = mock(GsTaskMapper.class);
        GsRoundMapper rounds = mock(GsRoundMapper.class);
        GsVisitorMapper visitors = mock(GsVisitorMapper.class);
        var service = new GsDispatchServiceImpl(tasks, rounds, visitors, mock(GsInvitationMapper.class),
            mock(GsAdmissionMapper.class), mock(GsRepeatRule.class), mock(GsAnswerSheetMapper.class),
            mock(GsInvitationService.class), mock(GsTaskOpenService.class), mock(GsAdmissionService.class), mock(GsRoundExamService.class), mock(GsAuditLogService.class),
            mock(GsNotifyService.class), mock(PlatformTransactionManager.class));
        GsCandidateBo query = new GsCandidateBo();
        query.setTaskId(10L);
        PageQuery page = new PageQuery(10, 1);
        GsTask task = new GsTask();
        task.setRoundId(30L);
        task.setStatus(GsTaskStatus.UNASSIGNED);
        GsRound round = new GsRound();
        round.setStatus(GsRoundStatus.RUNNING);
        when(tasks.selectById(10L)).thenReturn(task);
        when(rounds.selectById(30L)).thenReturn(round);
        GsVisitor visitor = new GsVisitor();
        visitor.setVisitorId(40L);
        visitor.setMobile("13812345678");
        when(visitors.selectPage(any(), any())).thenReturn(new Page<GsVisitor>().setRecords(List.of(visitor)));
        try (var guard = mockStatic(GsTenantGuard.class); var permissions = mockStatic(StpUtil.class)) {
            guard.when(GsTenantGuard::requireBrandTenant).thenReturn("brand");
            assertEquals("138****5678", service.candidates(query, page).getRows().getFirst().getMobile());
            permissions.when(() -> StpUtil.hasPermission("gs:dispatch:invite")).thenReturn(true);
            assertEquals("13812345678", service.candidates(query, page).getRows().getFirst().getMobile());

            task.setStatus(GsTaskStatus.READY);
            assertEquals("138****5678", service.candidates(query, page).getRows().getFirst().getMobile());
            task.setStatus(GsTaskStatus.UNASSIGNED);
            round.setStatus(GsRoundStatus.FINISHED);
            assertEquals("138****5678", service.candidates(query, page).getRows().getFirst().getMobile());
        }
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

    @Test
    void historyKeepsResponsesButDistinguishesBlockedInvitationsAndExpiredSends() {
        GsTaskMapper tasks = mock(GsTaskMapper.class);
        GsRoundMapper rounds = mock(GsRoundMapper.class);
        GsInvitationMapper invitations = mock(GsInvitationMapper.class);
        GsDispatchServiceImpl service = new GsDispatchServiceImpl(tasks, rounds, mock(GsVisitorMapper.class),
            invitations, mock(GsAdmissionMapper.class), new GsRepeatRule(tasks), mock(GsAnswerSheetMapper.class),
            mock(GsInvitationService.class), mock(GsTaskOpenService.class), mock(GsAdmissionService.class), mock(GsRoundExamService.class), mock(GsAuditLogService.class),
            mock(GsNotifyService.class), mock(PlatformTransactionManager.class));
        GsTask task = new GsTask();
        task.setRoundId(30L);
        GsRound round = new GsRound();
        round.setRoundId(30L);
        round.setProjectId(20L);
        GsTask assigned = new GsTask();
        assigned.setRoundId(30L);
        assigned.setVisitorId(40L);
        when(tasks.selectById(10L)).thenReturn(task);
        when(rounds.selectById(30L)).thenReturn(round);
        when(tasks.selectList(any())).thenReturn(List.of(assigned));
        GsInvitation accepted = invitation(40L, GsInvitationStatus.ACCEPTED, new Date(0));
        GsInvitation expired = invitation(40L, GsInvitationStatus.SENT, new Date(0));
        GsInvitation rejected = invitation(40L, GsInvitationStatus.REJECTED, new Date(0));
        GsInvitation pending = invitation(41L, GsInvitationStatus.SENT, new Date(Long.MAX_VALUE));
        when(invitations.selectList(any())).thenReturn(List.of(accepted, expired, rejected, pending));
        try (var guard = mockStatic(GsTenantGuard.class)) {
            guard.when(GsTenantGuard::requireBrandTenant).thenReturn("brand");
            var history = service.invitations(10L);
            assertEquals(GsInvitationStatus.ACCEPTED, history.get(0).getStatus());
            assertEquals(GsRepeatRule.SAME_ROUND_REASON, history.get(0).getBlockedReason());
            assertEquals(GsInvitationStatus.EXPIRED, history.get(1).getStatus());
            assertNull(history.get(1).getBlockedReason());
            assertNull(history.get(2).getBlockedReason());
            assertNull(history.get(3).getBlockedReason());
            assertEquals(GsInvitationStatus.SENT, expired.getStatus());
        }
    }

    private static GsInvitation invitation(Long visitorId, String status, Date expireTime) {
        GsInvitation invitation = new GsInvitation();
        invitation.setVisitorId(visitorId);
        invitation.setStatus(status);
        invitation.setExpireTime(expireTime);
        return invitation;
    }

    @Test
    void batchInviteRequiresInvitePermissionAndBrandBeforeReadingTasks() throws NoSuchMethodException {
        var permission = GsDispatchController.class.getMethod("batchInvite", GsBatchInviteBo.class)
            .getAnnotation(SaCheckPermission.class);
        assertArrayEquals(new String[]{"gs:dispatch:invite"}, permission.value());
        GsTaskMapper tasks = mock(GsTaskMapper.class);
        GsRoundMapper rounds = mock(GsRoundMapper.class);
        GsDispatchServiceImpl service = new GsDispatchServiceImpl(tasks, rounds, mock(GsVisitorMapper.class),
            mock(GsInvitationMapper.class), mock(GsAdmissionMapper.class), new GsRepeatRule(tasks),
            mock(GsAnswerSheetMapper.class), mock(GsInvitationService.class), mock(GsTaskOpenService.class), mock(GsAdmissionService.class), mock(GsRoundExamService.class),
            mock(GsAuditLogService.class), mock(GsNotifyService.class), mock(PlatformTransactionManager.class));
        try (var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("000000");
            assertThrows(ServiceException.class, () -> service.batchInvite(batchRequest()));
            verifyNoInteractions(tasks, rounds);
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            GsRound finished = new GsRound();
            finished.setStatus(GsRoundStatus.FINISHED);
            when(rounds.selectById(30L)).thenReturn(finished);
            assertThrows(ServiceException.class, () -> service.batchInvite(batchRequest()));
            verifyNoInteractions(tasks);
        }
    }

    private static GsBatchInviteBo batchRequest() {
        GsBatchInviteBo bo = new GsBatchInviteBo();
        bo.setRoundId(30L);
        bo.setVisitorId(40L);
        bo.setTaskIds(List.of(10L, 11L, 12L, 13L, 10L, 14L));
        return bo;
    }

    private static GsTask storeTask(long id, String status) {
        GsTask task = new GsTask();
        task.setTaskId(id);
        task.setStoreId(id + 100);
        task.setRoundId(30L);
        task.setProjectId(20L);
        task.setStatus(status);
        return task;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void batchInvitesOneVisitorPerDistinctEligibleStoreWithoutAssigning(boolean alreadyAssigned) {
        GsTaskMapper tasks = mock(GsTaskMapper.class);
        GsRoundMapper rounds = mock(GsRoundMapper.class);
        GsVisitorMapper visitors = mock(GsVisitorMapper.class);
        GsInvitationMapper invitations = mock(GsInvitationMapper.class);
        GsTaskOpenService open = mock(GsTaskOpenService.class);
        GsNotifyService notify = mock(GsNotifyService.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        GsDispatchServiceImpl service = new GsDispatchServiceImpl(tasks, rounds, visitors, invitations,
            mock(GsAdmissionMapper.class), new GsRepeatRule(tasks), mock(GsAnswerSheetMapper.class),
            mock(GsInvitationService.class), open, mock(GsAdmissionService.class), mock(GsRoundExamService.class), mock(GsAuditLogService.class), notify, tx);
        GsRound round = new GsRound();
        round.setRoundId(30L);
        round.setProjectId(20L);
        round.setStatus(GsRoundStatus.RUNNING);
        round.setConfigSnapshot("{\"repeatLimitMonths\":0}");
        GsVisitor visitor = new GsVisitor();
        visitor.setVisitorId(40L);
        visitor.setStatus(GsVisitorConstants.STATUS_NORMAL);
        GsTask first = storeTask(10L, GsTaskStatus.UNASSIGNED);
        GsTask last = storeTask(14L, GsTaskStatus.UNASSIGNED);
        GsTask occupied = storeTask(12L, GsTaskStatus.GATED);
        occupied.setVisitorId(alreadyAssigned ? 40L : 41L);
        GsInvitation existing = invitation(40L, GsInvitationStatus.ACCEPTED, null);
        existing.setTaskId(11L);
        when(rounds.selectById(30L)).thenReturn(round);
        when(visitors.selectList(any())).thenReturn(List.of(visitor));
        when(invitations.selectList(any())).thenReturn(List.of(existing));
        when(tx.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        when(tasks.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        when(tasks.selectList(any())).thenAnswer(call -> {
            LambdaQueryWrapper<GsTask> query = call.getArgument(0);
            String sql = query.getSqlSegment();
            if (sql.contains("visitor_id IN")) {
                return alreadyAssigned ? List.of(occupied) : List.of();
            }
            // 13 属于其他轮次，实际查询必须在读取时限定本轮。
            assertTrue(sql.contains("round_id =") && sql.contains("task_id IN"), sql);
            assertTrue(query.getParamNameValuePairs().values().containsAll(List.of(30L, 10L, 11L, 12L, 13L, 14L)));
            return List.of(last, occupied, storeTask(11L, GsTaskStatus.UNASSIGNED), first);
        });
        try (var guard = mockStatic(GsTenantGuard.class); var login = mockStatic(LoginHelper.class)) {
            guard.when(GsTenantGuard::requireBrandTenant).thenReturn("brand");
            login.when(LoginHelper::getUserId).thenReturn(1L);
            var results = service.batchInvite(batchRequest());
            assertEquals(List.of(10L, 11L, 12L, 13L, 14L), results.stream().map(GsBatchInviteResultVo::getTaskId).toList());
            assertEquals(List.of(!alreadyAssigned, false, false, false, !alreadyAssigned),
                results.stream().map(GsBatchInviteResultVo::getSuccess).toList());
            assertEquals("只有待分配的任务才能发送邀请", results.get(2).getMessage());
            assertEquals("任务不存在或不属于当前轮次", results.get(3).getMessage());
            if (alreadyAssigned) {
                assertEquals(GsRepeatRule.SAME_ROUND_REASON, results.getFirst().getMessage());
                assertEquals(GsRepeatRule.SAME_ROUND_REASON, results.getLast().getMessage());
            } else {
                assertEquals("已有有效邀请", results.get(1).getMessage());
            }
        }
        verifyNoInteractions(open);
        if (alreadyAssigned) {
            verify(invitations, never()).insert(any(GsInvitation.class));
            verifyNoInteractions(notify);
        } else {
            var inserted = ArgumentCaptor.forClass(GsInvitation.class);
            verify(invitations, times(2)).insert(inserted.capture());
            assertEquals(List.of(10L, 14L), inserted.getAllValues().stream().map(GsInvitation::getTaskId).toList());
            for (GsInvitation sent : inserted.getAllValues()) {
                assertEquals(30L, sent.getRoundId());
                assertEquals(40L, sent.getVisitorId());
                assertEquals(GsInvitationStatus.SENT, sent.getStatus());
            }
            for (GsTask task : List.of(first, last)) {
                verify(notify).invitation(eq(visitor), eq(task), eq(round), any(), any());
                assertEquals(GsTaskStatus.UNASSIGNED, task.getStatus());
                assertNull(task.getVisitorId());
            }
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void resendAfterExpiryRechecksSameRoundUnderLockEvenWithZeroMonths(boolean alreadyAssigned) {
        GsTaskMapper tasks = mock(GsTaskMapper.class);
        GsRoundMapper rounds = mock(GsRoundMapper.class);
        GsVisitorMapper visitors = mock(GsVisitorMapper.class);
        GsInvitationMapper invitations = mock(GsInvitationMapper.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        GsInvitationService invitationService = mock(GsInvitationService.class);
        GsDispatchServiceImpl service = new GsDispatchServiceImpl(tasks, rounds, visitors,
            invitations, mock(GsAdmissionMapper.class), new GsRepeatRule(tasks), mock(GsAnswerSheetMapper.class),
            invitationService, mock(GsTaskOpenService.class), mock(GsAdmissionService.class), mock(GsRoundExamService.class), mock(GsAuditLogService.class),
            mock(GsNotifyService.class), tx);
        GsTask task = new GsTask();
        task.setTaskId(10L);
        task.setProjectId(20L);
        task.setRoundId(30L);
        task.setStatus(GsTaskStatus.UNASSIGNED);
        GsRound round = new GsRound();
        round.setRoundId(30L);
        round.setProjectId(20L);
        round.setStatus(GsRoundStatus.RUNNING);
        round.setConfigSnapshot("{\"repeatLimitMonths\":0}");
        GsVisitor visitor = new GsVisitor();
        visitor.setVisitorId(40L);
        visitor.setStatus(GsVisitorConstants.STATUS_NORMAL);
        GsTask assigned = new GsTask();
        assigned.setRoundId(30L);
        assigned.setVisitorId(40L);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(tasks.selectById(10L)).thenReturn(task);
        when(rounds.selectById(30L)).thenReturn(round);
        when(visitors.selectList(any())).thenReturn(List.of(visitor));
        when(tasks.selectList(any())).thenReturn(alreadyAssigned ? List.of(assigned) : List.of());
        when(tasks.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        GsInvitation expired = invitation(40L, GsInvitationStatus.SENT, new Date(0));
        when(invitations.selectList(any())).thenReturn(List.of(expired));
        GsInviteBo bo = new GsInviteBo();
        bo.setTaskId(10L);
        bo.setVisitorIds(List.of(40L));
        try (var guard = mockStatic(GsTenantGuard.class); var login = mockStatic(LoginHelper.class)) {
            guard.when(GsTenantGuard::requireBrandTenant).thenReturn("brand");
            login.when(LoginHelper::getUserId).thenReturn(1L);
            var result = service.invite(bo).getFirst();
            if (alreadyAssigned) {
                assertFalse(result.getSuccess());
                assertEquals(GsRepeatRule.SAME_ROUND_REASON, result.getMessage());
            } else {
                assertTrue(result.getSuccess());
            }
        }
        var order = inOrder(tasks, tx, invitations, invitationService);
        order.verify(tx).getTransaction(any());
        order.verify(tasks).lockProjectAssignment("brand:20:40");
        order.verify(tasks).selectList(any());
        if (alreadyAssigned) {
            verify(invitations, never()).insert(any(GsInvitation.class));
            verifyNoInteractions(invitationService);
        } else {
            order.verify(tasks).update(isNull(), any(LambdaUpdateWrapper.class));
            order.verify(invitationService).transit(expired, GsInvitationStatus.EXPIRED, "邀请过期");
            order.verify(invitations).insert(any(GsInvitation.class));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"sameRound", "project", "reclaimedSheet"})
    void selectRechecksAfterLocksAndDoesNotOpenOrNotifyOnRepeatOrReclaimedSheet(String scenario) {
        boolean reclaimedSheet = "reclaimedSheet".equals(scenario);
        boolean sameRound = "sameRound".equals(scenario);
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
            admissions, new GsRepeatRule(tasks), sheets, invitationService, openService, mock(GsAdmissionService.class), mock(GsRoundExamService.class), audit, notify,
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
        existing.setRoundId(sameRound ? 30L : 31L);
        existing.setVisitorId(40L);
        GsRound round = new GsRound();
        round.setConfigSnapshot(sameRound ? "{\"repeatLimitMonths\":0}" : "{\"repeatLimitMonths\":6}");
        when(rounds.selectById(30L)).thenReturn(round);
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
            String expected = sameRound ? GsRepeatRule.SAME_ROUND_REASON : GsRepeatRule.reason(6);
            assertEquals(reclaimedSheet ? "该访问员在此任务有已收回的补正答卷，请另派访问员" : expected, error.getMessage());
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
