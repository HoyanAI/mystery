package org.dromara.gs.appeal.service;

import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.appeal.domain.GsAppeal;
import org.dromara.gs.appeal.mapper.GsAppealMapper;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.audit.mapper.GsAuditLogMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 自动结案：按条件更新，更新到 0 行不写审计，审计操作人为空
 */
@Tag("dev")
@Tag("prod")
class GsAppealAutoCloseServiceTest {

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsAppeal.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsAuditLog.class);
    }

    private static GsAppeal row(long id, String status) {
        GsAppeal a = new GsAppeal();
        a.setAppealId(id);
        a.setTenantId("100001");
        a.setStatus(status);
        return a;
    }

    @Test
    @SuppressWarnings("unchecked")
    void closesOnlyWhenStatusUnchanged() {
        GsAppealMapper mapper = mock(GsAppealMapper.class);
        GsAuditLogMapper logMapper = mock(GsAuditLogMapper.class);
        when(mapper.selectList(any())).thenReturn(List.of(row(1, "rejected"), row(2, "adjusted")));
        when(mapper.update(isNull(), any())).thenReturn(1, 0);
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        when(tm.getTransaction(any())).thenReturn(mock(org.springframework.transaction.TransactionStatus.class));
        GsAppealAutoCloseService service = new GsAppealAutoCloseService(mapper, logMapper, tm);
        try (MockedStatic<TenantHelper> t = mockStatic(TenantHelper.class)) {
            t.when(() -> TenantHelper.ignore(any(Supplier.class))).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(0)).get());
            t.when(() -> TenantHelper.dynamic(anyString(), any(Supplier.class))).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
            int n = service.closeStale(7);
            assertEquals(1, n);
            ArgumentCaptor<GsAuditLog> log = ArgumentCaptor.forClass(GsAuditLog.class);
            verify(logMapper, org.mockito.Mockito.times(1)).insert(log.capture());
            assertEquals("auto_close", log.getValue().getAction());
            assertEquals("裁定后 7 天未确认，系统自动结案", log.getValue().getReason());
            assertNull(log.getValue().getOperator());
            assertEquals(1L, log.getValue().getBizId());
        }
    }
}
