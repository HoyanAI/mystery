package org.dromara.gs.invitation.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.invitation.domain.GsTaskReminder;
import org.dromara.gs.invitation.mapper.GsTaskReminderMapper;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 提醒去重：唯一索引冲突视为已提醒；按租户上下文处理；ready_time 为空不处理
 */
@Tag("dev")
@Tag("prod")
class GsReminderServiceTest {

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsTask.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsRound.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsVisitor.class);
    }

    private final GsTaskMapper taskMapper = mock(GsTaskMapper.class);
    private final GsRoundMapper roundMapper = mock(GsRoundMapper.class);
    private final GsVisitorMapper visitorMapper = mock(GsVisitorMapper.class);
    private final GsTaskReminderMapper reminderMapper = mock(GsTaskReminderMapper.class);
    private final GsNotifyService notifyService = mock(GsNotifyService.class);
    private final PlatformTransactionManager txm = new PlatformTransactionManager() {
        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            return new SimpleTransactionStatus();
        }

        @Override
        public void commit(TransactionStatus status) {
        }

        @Override
        public void rollback(TransactionStatus status) {
        }
    };

    private GsReminderService service() {
        return new GsReminderService(taskMapper, roundMapper, visitorMapper, reminderMapper, notifyService, txm);
    }

    private static GsTask task(String tenant, long id, String status, Date readyTime) {
        GsTask t = new GsTask();
        t.setTenantId(tenant);
        t.setTaskId(id);
        t.setRoundId(5L);
        t.setVisitorId(9L);
        t.setStatus(status);
        t.setReadyTime(readyTime);
        return t;
    }

    @SuppressWarnings("unchecked")
    private MockedStatic<TenantHelper> tenantHelper(List<String> events) {
        MockedStatic<TenantHelper> helper = mockStatic(TenantHelper.class);
        helper.when(() -> TenantHelper.ignore(any(Supplier.class))).thenAnswer(inv -> {
            events.add("ignore");
            return ((Supplier<Object>) inv.getArgument(0)).get();
        });
        helper.when(() -> TenantHelper.dynamic(anyString(), any(Supplier.class))).thenAnswer(inv -> {
            events.add("dynamic:" + inv.getArgument(0));
            return ((Supplier<Object>) inv.getArgument(1)).get();
        });
        return helper;
    }

    private void stubTenantData(Date readyTime) {
        GsRound round = new GsRound();
        round.setRoundId(5L);
        round.setConfigSnapshot("{\"reminderHoursEnabled\":true,\"reminderHours\":72,\"reminderDaysEnabled\":false,\"reminderDays\":7}");
        when(roundMapper.selectList(any(Wrapper.class))).thenReturn(List.of(round));
        GsVisitor v = new GsVisitor();
        v.setVisitorId(9L);
        v.setEmail("v@example.com");
        when(visitorMapper.selectList(any(Wrapper.class))).thenReturn(List.of(v));
    }

    @Test
    void sendsOnceThenDuplicateIsTreatedAsAlreadyReminded() {
        Date ready = new Date(System.currentTimeMillis() - 80 * 3600_000L);
        GsTask found = task("T1", 1, GsTaskStatus.READY, null);
        // 第一次查询（忽略租户）只返回租户与编号；租户内再查完整任务
        when(taskMapper.selectList(any(Wrapper.class)))
            .thenReturn(List.of(found), List.of(task("T1", 1, GsTaskStatus.READY, ready)),
                List.of(found), List.of(task("T1", 1, GsTaskStatus.READY, ready)));
        stubTenantData(ready);
        // 第一次插入成功，第二次撞唯一索引
        when(reminderMapper.insert(any(GsTaskReminder.class))).thenReturn(1).thenThrow(new DuplicateKeyException("dup"));
        List<String> events = new ArrayList<>();
        try (MockedStatic<TenantHelper> ignored = tenantHelper(events)) {
            assertEquals(1, service().remindDue());
            assertEquals(0, service().remindDue());
        }
        verify(notifyService, times(1)).reminder(any(GsVisitor.class), any(GsTask.class), any(GsRound.class), eq("hours"), eq(72));
        assertEquals(List.of("ignore", "dynamic:T1", "ignore", "dynamic:T1"), events);
    }

    @Test
    void nothingDueMeansNoInsertAndNoMail() {
        // 计时只过了 10 小时，小时提醒（72）未到
        Date ready = new Date(System.currentTimeMillis() - 10 * 3600_000L);
        GsTask found = task("T1", 1, GsTaskStatus.READY, null);
        when(taskMapper.selectList(any(Wrapper.class)))
            .thenReturn(List.of(found), List.of(task("T1", 1, GsTaskStatus.READY, ready)));
        stubTenantData(ready);
        try (MockedStatic<TenantHelper> ignored = tenantHelper(new ArrayList<>())) {
            assertEquals(0, service().remindDue());
        }
        verify(reminderMapper, never()).insert(any(GsTaskReminder.class));
        verify(notifyService, never()).reminder(any(), any(), any(), anyString(), anyInt());
    }

    @Test
    void insertFailureOtherThanDuplicateIsSwallowedPerTask() {
        Date ready = new Date(System.currentTimeMillis() - 80 * 3600_000L);
        GsTask found = task("T1", 1, GsTaskStatus.READY, null);
        when(taskMapper.selectList(any(Wrapper.class)))
            .thenReturn(List.of(found), List.of(task("T1", 1, GsTaskStatus.READY, ready)));
        stubTenantData(ready);
        doThrow(new RuntimeException("db down")).when(reminderMapper).insert(any(GsTaskReminder.class));
        try (MockedStatic<TenantHelper> ignored = tenantHelper(new ArrayList<>())) {
            assertEquals(0, service().remindDue());
        }
        verify(notifyService, never()).reminder(any(), any(), any(), anyString(), anyInt());
    }

    @Test
    void examReminderUsesAssignedTimeAndDedupes() {
        GsTask t = task("T1", 1, GsTaskStatus.GATED, null);
        t.setAssignedTime(new Date(System.currentTimeMillis() - 80 * 3600_000L));
        when(taskMapper.selectList(any(Wrapper.class))).thenReturn(List.of(t));
        GsRound round = new GsRound();
        round.setRoundId(5L);
        round.setConfigSnapshot("{\"reminderHours\":72,\"reminderDaysEnabled\":false}");
        when(roundMapper.selectById(5L)).thenReturn(round);
        GsVisitor v = new GsVisitor();
        v.setStatus("0");
        when(visitorMapper.selectById(9L)).thenReturn(v);
        org.mockito.ArgumentCaptor<GsTaskReminder> saved = org.mockito.ArgumentCaptor.forClass(GsTaskReminder.class);
        when(reminderMapper.insert(any(GsTaskReminder.class))).thenReturn(1).thenThrow(new DuplicateKeyException("dup"));
        try (MockedStatic<TenantHelper> ignored = tenantHelper(new ArrayList<>())) {
            assertEquals(1, service().remindExamDue());
            assertEquals(0, service().remindExamDue());
        }
        verify(reminderMapper, times(2)).insert(saved.capture());
        assertEquals("exam_hours", saved.getValue().getKind());
        assertEquals(t.getAssignedTime(), saved.getValue().getReadyTime());
        verify(notifyService, times(1)).examReminder(v, t, round, "hours", 72);
    }
}
