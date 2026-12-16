package org.dromara.gs.task.listener;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.dromara.gs.invitation.service.GsInvitationService;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.dromara.gs.visitor.event.GsVisitorDeactivatedEvent;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 访问员停用：按租户分组撤回。模拟 Mapper 与租户切换，不连库
 */
@Tag("dev")
@Tag("prod")
class GsVisitorDeactivatedListenerTest {

    @org.junit.jupiter.api.BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, org.dromara.gs.task.domain.GsTask.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsInvitation.class);
    }

    private static GsTask found(String tenant, long taskId) {
        GsTask t = new GsTask();
        t.setTenantId(tenant);
        t.setTaskId(taskId);
        return t;
    }

    private static GsTask full(long taskId, long visitorId, String status) {
        GsTask t = new GsTask();
        t.setTaskId(taskId);
        t.setVisitorId(visitorId);
        t.setStatus(status);
        return t;
    }

    private GsTaskMapper taskMapper = mock(GsTaskMapper.class);
    private GsTaskTransitionService transition = mock(GsTaskTransitionService.class);
    private GsInvitationMapper invitationMapper = mock(GsInvitationMapper.class);
    private GsInvitationService invitationService = mock(GsInvitationService.class);
    private RecordingTxManager txm = new RecordingTxManager();

    private GsVisitorDeactivatedListener listener() {
        return new GsVisitorDeactivatedListener(taskMapper, transition, invitationMapper, invitationService, txm);
    }

    /** 内存事务管理器：只记录开始、提交、回滚与传播行为，配合真实的 TransactionTemplate 语义 */
    static class RecordingTxManager implements PlatformTransactionManager {
        final List<Integer> propagation = new ArrayList<>();
        int commits;
        int rollbacks;

        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            propagation.add(definition.getPropagationBehavior());
            return new SimpleTransactionStatus();
        }

        @Override
        public void commit(TransactionStatus status) {
            commits++;
        }

        @Override
        public void rollback(TransactionStatus status) {
            rollbacks++;
        }
    }

    @SuppressWarnings("unchecked")
    private MockedStatic<TenantHelper> tenantHelper(List<String> dynamicTenants, List<String> events) {
        MockedStatic<TenantHelper> helper = mockStatic(TenantHelper.class);
        helper.when(() -> TenantHelper.ignore(any(Supplier.class))).thenAnswer(inv -> {
            events.add("ignore");
            return ((Supplier<Object>) inv.getArgument(0)).get();
        });
        helper.when(() -> TenantHelper.dynamic(anyString(), any(Runnable.class))).thenAnswer(inv -> {
            dynamicTenants.add(inv.getArgument(0));
            events.add("dynamic:" + inv.getArgument(0));
            ((Runnable) inv.getArgument(1)).run();
            return null;
        });
        return helper;
    }

    @Test
    void withdrawsGroupedByTenantInsideThatTenant() {
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            found("T1", 11), found("T2", 21), found("T1", 12)));
        when(taskMapper.selectById(11L)).thenReturn(full(11, 7, GsTaskStatus.GATED));
        when(taskMapper.selectById(12L)).thenReturn(full(12, 7, GsTaskStatus.DOING));
        when(taskMapper.selectById(21L)).thenReturn(full(21, 7, GsTaskStatus.READY));
        List<String> tenants = new ArrayList<>();
        List<String> events = new ArrayList<>();
        try (MockedStatic<TenantHelper> ignored = tenantHelper(tenants, events)) {
            listener().onDeactivated(new GsVisitorDeactivatedEvent(7L, "停用"));
        }
        // 先只读查邀请、再只读查任务，然后每个租户切换一次
        assertEquals(List.of("ignore", "ignore", "dynamic:T1", "dynamic:T2"), events);
        verify(transition, org.mockito.Mockito.times(3)).withdraw(any(GsTask.class), eq("访问员停用"));
        InOrder order = inOrder(taskMapper, transition);
        order.verify(taskMapper).selectList(any(Wrapper.class));
        order.verify(taskMapper).selectById(11L);
        order.verify(transition).withdraw(any(GsTask.class), anyString());
    }

    @Test
    void skipsTasksWhoseStateOrOwnerChangedSinceQuery() {
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            found("T1", 11), found("T1", 12), found("T1", 13), found("T1", 14)));
        when(taskMapper.selectById(11L)).thenReturn(full(11, 7, GsTaskStatus.SCORING));
        when(taskMapper.selectById(12L)).thenReturn(full(12, 8, GsTaskStatus.READY));
        when(taskMapper.selectById(13L)).thenReturn(null);
        when(taskMapper.selectById(14L)).thenReturn(full(14, 7, GsTaskStatus.READY));
        try (MockedStatic<TenantHelper> ignored = tenantHelper(new ArrayList<>(), new ArrayList<>())) {
            listener().withdrawAll(7L, "拉黑");
        }
        verify(transition, org.mockito.Mockito.times(1)).withdraw(any(GsTask.class), eq("拉黑"));
    }

    @Test
    void oneFailingTaskOrTenantDoesNotBlockOthers() {
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            found("T1", 11), found("T1", 12), found("T2", 21)));
        GsTask t11 = full(11, 7, GsTaskStatus.READY);
        GsTask t12 = full(12, 7, GsTaskStatus.READY);
        GsTask t21 = full(21, 7, GsTaskStatus.READY);
        when(taskMapper.selectById(11L)).thenReturn(t11);
        when(taskMapper.selectById(12L)).thenReturn(t12);
        when(taskMapper.selectById(21L)).thenReturn(t21);
        doThrow(new ServiceException("状态已变化，请刷新")).when(transition).withdraw(eq(t11), anyString());
        try (MockedStatic<TenantHelper> ignored = tenantHelper(new ArrayList<>(), new ArrayList<>())) {
            listener().withdrawAll(7L, "停用");
        }
        verify(transition).withdraw(eq(t12), anyString());
        verify(transition).withdraw(eq(t21), anyString());
        // 每个任务一个独立事务（REQUIRES_NEW）：3 个开始，1 个回滚（t11），2 个提交
        assertEquals(3, txm.propagation.size());
        assertTrue(txm.propagation.stream().allMatch(p -> p == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        assertEquals(1, txm.rollbacks);
        assertEquals(2, txm.commits);
    }

    @Test
    void noTasksMeansNoTenantSwitch() {
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        List<String> events = new ArrayList<>();
        try (MockedStatic<TenantHelper> ignored = tenantHelper(new ArrayList<>(), events)) {
            listener().withdrawAll(7L, "停用");
        }
        assertEquals(List.of("ignore", "ignore"), events);
        verify(transition, never()).withdraw(any(), anyString());
        verify(invitationService, never()).revokeOpenByIds(any(), anyString());
    }

    private static GsInvitation foundInvitation(String tenant, long id) {
        GsInvitation i = new GsInvitation();
        i.setTenantId(tenant);
        i.setInvitationId(id);
        i.setStatus(GsInvitationStatus.SENT);
        return i;
    }

    @Test
    void revokesOpenInvitationsPerTenantBeforeWithdrawingTasks() {
        when(invitationMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            foundInvitation("T1", 101), foundInvitation("T2", 201), foundInvitation("T1", 102)));
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        List<String> events = new ArrayList<>();
        try (MockedStatic<TenantHelper> ignored = tenantHelper(new ArrayList<>(), events)) {
            listener().onDeactivated(new GsVisitorDeactivatedEvent(7L, "停用"));
        }
        assertEquals(List.of("ignore", "dynamic:T1", "dynamic:T2", "ignore"), events);
        verify(invitationService).revokeOpenByIds(eq(List.of(101L, 102L)), eq("访问员停用"));
        verify(invitationService).revokeOpenByIds(eq(List.of(201L)), eq("访问员停用"));
    }

    @Test
    void invitationRevokeFailureDoesNotStopTaskWithdrawal() {
        when(invitationMapper.selectList(any(Wrapper.class))).thenReturn(List.of(foundInvitation("T1", 101)));
        org.mockito.Mockito.doThrow(new ServiceException("x")).when(invitationService).revokeOpenByIds(any(), anyString());
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of(found("T1", 11)));
        when(taskMapper.selectById(11L)).thenReturn(full(11, 7, GsTaskStatus.READY));
        try (MockedStatic<TenantHelper> ignored = tenantHelper(new ArrayList<>(), new ArrayList<>())) {
            listener().withdrawAll(7L, "停用");
        }
        verify(transition).withdraw(any(GsTask.class), eq("停用"));
    }

    @Test
    void confirmedDisableWithdrawsReturnedAcrossBrandsAndOnlyReportsRemainingWork() {
        GsTask failed = full(11, 7, GsTaskStatus.RETURNED);
        GsTask withdrawn = full(21, 7, GsTaskStatus.RETURNED);
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of(found("T1", 11), found("T2", 21)));
        when(taskMapper.selectById(11L)).thenReturn(failed);
        when(taskMapper.selectById(21L)).thenReturn(withdrawn);
        when(taskMapper.selectCount(any(Wrapper.class))).thenReturn(1L);
        when(invitationMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        doThrow(new ServiceException("撤回失败")).when(transition).withdrawAfterDeactivation(eq(failed), anyString());

        List<String> tenants = new ArrayList<>();
        try (MockedStatic<TenantHelper> ignored = tenantHelper(tenants, new ArrayList<>())) {
            var pending = listener().withdrawAfterDisable(7L);
            assertEquals(1, pending.tasks());
            assertEquals(0, pending.invitations());
        }
        assertEquals(List.of("T1", "T2"), tenants);
        verify(transition).withdrawAfterDeactivation(eq(withdrawn), eq("访问员停用"));
        verify(transition, never()).withdraw(any(), anyString());
    }
}
