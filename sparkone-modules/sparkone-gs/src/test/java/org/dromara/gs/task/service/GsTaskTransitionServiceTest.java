package org.dromara.gs.task.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.invitation.service.GsInvitationService;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsPriceAdjust;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsPriceAdjustMapper;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 撤回与取消的联动：撤销邀请、撤回次数、通知
 */
@Tag("dev")
@Tag("prod")
class GsTaskTransitionServiceTest {

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsTask.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsVisitor.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsPriceAdjust.class);
    }

    private final GsTaskMapper taskMapper = mock(GsTaskMapper.class);
    private final GsPriceAdjustMapper priceAdjustMapper = mock(GsPriceAdjustMapper.class);
    private final GsAuditLogService audit = mock(GsAuditLogService.class);
    private final GsInvitationService invitationService = mock(GsInvitationService.class);
    private final GsNotifyService notifyService = mock(GsNotifyService.class);
    private final GsVisitorMapper visitorMapper = mock(GsVisitorMapper.class);
    private final org.dromara.gs.attachment.service.GsUploadCleanupService uploadCleanup =
        mock(org.dromara.gs.attachment.service.GsUploadCleanupService.class);

    private final GsAdmissionMapper admissionMapper = mock(GsAdmissionMapper.class);

    private GsTaskTransitionService service() {
        return new GsTaskTransitionService(taskMapper, priceAdjustMapper, audit, invitationService, notifyService, visitorMapper, uploadCleanup, admissionMapper);
    }

    private static GsTask task(String status) {
        GsTask t = new GsTask();
        t.setTaskId(1L);
        t.setRoundId(2L);
        t.setVisitorId(7L);
        t.setStatus(status);
        return t;
    }

    @Test
    void withdrawRevokesSelectedInvitationCountsWithdrawalAndNotifies() {
        when(taskMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        GsVisitor v = new GsVisitor();
        when(visitorMapper.selectById(7L)).thenReturn(v);
        GsTask t = task(GsTaskStatus.READY);
        service().withdraw(t, "原因");
        var order = org.mockito.Mockito.inOrder(admissionMapper, taskMapper);
        order.verify(admissionMapper).lockKey("2:7");
        order.verify(taskMapper).update(any(), any(Wrapper.class));
        verify(invitationService).revokeActiveOfTask(eq(1L), eq(7L), anyString());
        verify(uploadCleanup).clearUploadingOf(1L, 7L);
        verify(visitorMapper).update(isNull(), any(Wrapper.class));
        verify(notifyService).taskWithdrawn(v, t, "原因");
    }

    @Test
    void failedConditionalUpdateDoesNotTouchInvitationsOrCounters() {
        when(taskMapper.update(any(), any(Wrapper.class))).thenReturn(0);
        assertThrows(ServiceException.class, () -> service().withdraw(task(GsTaskStatus.READY), "x"));
        verify(invitationService, never()).revokeActiveOfTask(any(), any(), anyString());
        verify(visitorMapper, never()).update(any(), any(Wrapper.class));
    }

    @Test
    void onlyDeactivationCanWithdrawReturnedTaskAndItClearsQcState() {
        GsTask task = task(GsTaskStatus.RETURNED);
        task.setQcSampled(true);
        assertThrows(ServiceException.class, () -> service().withdraw(task, "手工收回"));
        when(taskMapper.update(any(), any(Wrapper.class))).thenAnswer(call -> {
            var update = call.<com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<GsTask>>getArgument(1);
            assertTrue(update.getSqlSet().contains("qc_sampled="));
            assertTrue(update.getSqlSegment().contains("visitor_id ="));
            assertTrue(update.getParamNameValuePairs().containsValue(Boolean.FALSE));
            return 1;
        });
        service().withdrawAfterDeactivation(task, "访问员停用");
        assertEquals(GsTaskStatus.UNASSIGNED, task.getStatus());
        assertNull(task.getVisitorId());
        verify(uploadCleanup).clearUploadingOf(1L, 7L);
    }

    @Test
    void cancelRevokesAllActiveInvitationsAndNotifiesOwner() {
        when(taskMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        when(priceAdjustMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        GsVisitor v = new GsVisitor();
        when(visitorMapper.selectById(7L)).thenReturn(v);
        GsTask t = task(GsTaskStatus.GATED);
        service().cancel(t, "不做了");
        var order = org.mockito.Mockito.inOrder(admissionMapper, taskMapper);
        order.verify(admissionMapper).lockKey("2:7");
        order.verify(taskMapper).update(any(), any(Wrapper.class));
        verify(invitationService).revokeActiveOfTask(eq(1L), isNull(), anyString());
        verify(notifyService).taskCancelled(v, t, "不做了");
    }

    @Test
    void cancelAlsoNotifiesInviteesWhoseInvitationWasRevoked() {
        when(taskMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        when(priceAdjustMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        org.dromara.gs.invitation.domain.GsInvitation sent = new org.dromara.gs.invitation.domain.GsInvitation();
        sent.setVisitorId(21L);
        sent.setStatus("sent");
        org.dromara.gs.invitation.domain.GsInvitation selected = new org.dromara.gs.invitation.domain.GsInvitation();
        selected.setVisitorId(7L);
        selected.setStatus("selected");
        when(invitationService.revokeActiveOfTask(eq(1L), isNull(), anyString())).thenReturn(List.of(sent, selected));
        GsVisitor invitee = new GsVisitor();
        invitee.setVisitorId(21L);
        when(visitorMapper.selectList(any(Wrapper.class))).thenReturn(List.of(invitee));
        GsVisitor owner = new GsVisitor();
        when(visitorMapper.selectById(7L)).thenReturn(owner);
        GsTask t = task(GsTaskStatus.GATED);
        service().cancel(t, "停办");
        verify(notifyService).taskCancelled(invitee, t, "停办");
        verify(notifyService).taskCancelled(owner, t, "停办");
    }

    @Test
    void cancelUnassignedTaskHasNoOwnerToNotifyButStillRevokesInvitations() {
        when(taskMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        when(priceAdjustMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        GsTask t = task(GsTaskStatus.UNASSIGNED);
        t.setVisitorId(null);
        service().cancel(t, "停办");
        verify(admissionMapper, never()).lockKey(anyString());
        verify(invitationService).revokeActiveOfTask(eq(1L), isNull(), anyString());
        verify(notifyService, never()).taskCancelled(any(), any(), anyString());
    }
}
