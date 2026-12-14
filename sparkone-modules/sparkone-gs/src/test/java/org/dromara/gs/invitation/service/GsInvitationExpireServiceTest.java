package org.dromara.gs.invitation.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 邀请过期：按租户逐个处理，只统计真正转移成功的
 */
@Tag("dev")
@Tag("prod")
class GsInvitationExpireServiceTest {

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsInvitation.class);
    }

    private final GsInvitationMapper mapper = mock(GsInvitationMapper.class);
    private final GsInvitationService invitationService = mock(GsInvitationService.class);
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

    private static GsInvitation inv(String tenant, long id) {
        GsInvitation i = new GsInvitation();
        i.setTenantId(tenant);
        i.setInvitationId(id);
        i.setStatus(GsInvitationStatus.SENT);
        return i;
    }

    @Test
    void expiresPerTenantAndCountsOnlySuccessfulTransitions() {
        GsInvitation a = inv("T1", 1);
        GsInvitation b = inv("T1", 2);
        GsInvitation c = inv("T2", 3);
        // 第 1 次是忽略租户的只读查询，之后每个租户一次重新读取
        when(mapper.selectList(any(Wrapper.class))).thenReturn(List.of(a, b, c), List.of(a, b), List.of(c));
        when(invitationService.transit(eq(a), eq(GsInvitationStatus.EXPIRED), anyString())).thenReturn(true);
        // b 在读取之后被访问员接受了：条件更新落空
        when(invitationService.transit(eq(b), eq(GsInvitationStatus.EXPIRED), anyString())).thenReturn(false);
        when(invitationService.transit(eq(c), eq(GsInvitationStatus.EXPIRED), anyString())).thenReturn(true);
        List<String> events = new ArrayList<>();
        try (MockedStatic<TenantHelper> helper = mockStatic(TenantHelper.class)) {
            helper.when(() -> TenantHelper.ignore(any(Supplier.class))).thenAnswer(inv -> {
                events.add("ignore");
                @SuppressWarnings("unchecked") Supplier<Object> s = (Supplier<Object>) inv.getArgument(0);
                return s.get();
            });
            helper.when(() -> TenantHelper.dynamic(anyString(), any(Supplier.class))).thenAnswer(inv -> {
                events.add("dynamic:" + inv.getArgument(0));
                @SuppressWarnings("unchecked") Supplier<Object> s = (Supplier<Object>) inv.getArgument(1);
                return s.get();
            });
            assertEquals(2, new GsInvitationExpireService(mapper, invitationService, txm).expireDue());
        }
        assertEquals(List.of("ignore", "dynamic:T1", "dynamic:T2"), events);
    }
}
