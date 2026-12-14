package org.dromara.gs.task.listener;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskOpenService;
import org.dromara.gs.visitor.event.GsVisitorVerifiedEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 访问员审核通过：按租户逐个推进待准入任务
 */
@Tag("dev")
@Tag("prod")
class GsVisitorVerifiedListenerTest {

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsTask.class);
    }

    private final GsTaskMapper taskMapper = mock(GsTaskMapper.class);
    private final GsTaskOpenService openService = mock(GsTaskOpenService.class);
    private final List<Integer> propagation = new ArrayList<>();
    private final PlatformTransactionManager txm = new PlatformTransactionManager() {
        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            propagation.add(definition.getPropagationBehavior());
            return new SimpleTransactionStatus();
        }

        @Override
        public void commit(TransactionStatus status) {
        }

        @Override
        public void rollback(TransactionStatus status) {
        }
    };

    private GsVisitorVerifiedListener listener() {
        return new GsVisitorVerifiedListener(taskMapper, openService, txm);
    }

    private static GsTask found(String tenant, long id) {
        GsTask t = new GsTask();
        t.setTenantId(tenant);
        t.setTaskId(id);
        return t;
    }

    private static GsTask full(long id, long visitorId, String status) {
        GsTask t = new GsTask();
        t.setTaskId(id);
        t.setVisitorId(visitorId);
        t.setStatus(status);
        return t;
    }

    @SuppressWarnings("unchecked")
    private MockedStatic<TenantHelper> tenantHelper(List<String> events) {
        MockedStatic<TenantHelper> helper = mockStatic(TenantHelper.class);
        helper.when(() -> TenantHelper.ignore(any(Supplier.class))).thenAnswer(inv -> {
            events.add("ignore");
            return ((Supplier<Object>) inv.getArgument(0)).get();
        });
        helper.when(() -> TenantHelper.dynamic(anyString(), any(Runnable.class))).thenAnswer(inv -> {
            events.add("dynamic:" + inv.getArgument(0));
            ((Runnable) inv.getArgument(1)).run();
            return null;
        });
        return helper;
    }

    @Test
    void opensGatedTasksPerTenantEachInOwnNewTransaction() {
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of(found("T1", 11), found("T2", 21), found("T1", 12)));
        GsTask t11 = full(11, 7, GsTaskStatus.GATED);
        GsTask t12 = full(12, 7, GsTaskStatus.GATED);
        GsTask t21 = full(21, 7, GsTaskStatus.GATED);
        when(taskMapper.selectById(11L)).thenReturn(t11);
        when(taskMapper.selectById(12L)).thenReturn(t12);
        when(taskMapper.selectById(21L)).thenReturn(t21);
        List<String> events = new ArrayList<>();
        try (MockedStatic<TenantHelper> ignored = tenantHelper(events)) {
            listener().onVerified(new GsVisitorVerifiedEvent(7L));
        }
        assertEquals(List.of("ignore", "dynamic:T1", "dynamic:T2"), events);
        verify(openService).tryOpen(t11);
        verify(openService).tryOpen(t12);
        verify(openService).tryOpen(t21);
        assertEquals(3, propagation.size());
        assertTrue(propagation.stream().allMatch(p -> p == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
    }

    @Test
    void skipsTasksWhoseStateOrOwnerChangedAndSurvivesFailures() {
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            found("T1", 11), found("T1", 12), found("T1", 13), found("T1", 14)));
        GsTask t11 = full(11, 7, GsTaskStatus.READY);
        GsTask t12 = full(12, 8, GsTaskStatus.GATED);
        GsTask t13 = full(13, 7, GsTaskStatus.GATED);
        GsTask t14 = full(14, 7, GsTaskStatus.GATED);
        when(taskMapper.selectById(11L)).thenReturn(t11);
        when(taskMapper.selectById(12L)).thenReturn(t12);
        when(taskMapper.selectById(13L)).thenReturn(t13);
        when(taskMapper.selectById(14L)).thenReturn(t14);
        doThrow(new ServiceException("boom")).when(openService).tryOpen(t13);
        try (MockedStatic<TenantHelper> ignored = tenantHelper(new ArrayList<>())) {
            listener().openAll(7L);
        }
        verify(openService, never()).tryOpen(t11);
        verify(openService, never()).tryOpen(t12);
        verify(openService, times(1)).tryOpen(t13);
        verify(openService, times(1)).tryOpen(t14);
    }

    @Test
    void noGatedTasksMeansNoTenantSwitch() {
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        List<String> events = new ArrayList<>();
        try (MockedStatic<TenantHelper> ignored = tenantHelper(events)) {
            listener().openAll(7L);
        }
        assertEquals(List.of("ignore"), events);
        verify(openService, never()).tryOpen(any());
    }
}
