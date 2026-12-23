package org.dromara.gs.mail.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.mail.domain.GsMailLog;
import org.dromara.gs.mail.mapper.GsMailLogMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.system.mapper.SysTenantMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

/**
 * 邮件服务：模式选择、记录写入（独立事务）、主题清洗、正文不含 HTML 转义逻辑
 */
@Tag("dev")
@Tag("prod")
class GsMailServiceTest {

    private final GsMailLogMapper mapper = mock(GsMailLogMapper.class);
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

    private GsMailLog captured() {
        ArgumentCaptor<GsMailLog> cap = ArgumentCaptor.forClass(GsMailLog.class);
        verify(mapper).insert(cap.capture());
        return cap.getValue();
    }

    @Test
    void mockModeWritesMockedRecordInNewTransaction() {
        GsMailService svc = new GsMailService(mapper, txm, false, true);
        assertEquals("mocked", svc.send("a@example.com", "主题", "正文", "invitation", 9L));
        GsMailLog log = captured();
        assertEquals("mocked", log.getStatus());
        assertEquals("a@example.com", log.getToAddress());
        assertEquals("invitation", log.getBizType());
        assertEquals(9L, log.getBizId());
        assertEquals(List.of(TransactionDefinition.PROPAGATION_REQUIRES_NEW), propagation);
    }

    @Test
    void neitherEnabledNorMockRecordsFailureAndThrows() {
        GsMailService svc = new GsMailService(mapper, txm, false, false);
        ServiceException ex = assertThrows(ServiceException.class, () -> svc.send("a@example.com", "s", "c", "task", 1L));
        assertEquals("邮件服务未配置", ex.getMessage());
        GsMailLog log = captured();
        assertEquals("failed", log.getStatus());
        assertEquals("邮件服务未配置", log.getError());
    }

    @Test
    void subjectCannotCarryLineBreaks() {
        assertEquals("a b", GsMailService.cleanSubject("a\r\nb"));
        assertEquals("", GsMailService.cleanSubject(null));
        assertEquals(200, GsMailService.cleanSubject("x".repeat(500)).length());
    }

    @Test
    void missingAddressIsRecordedAsFailed() {
        GsMailService svc = new GsMailService(mapper, txm, false, true);
        svc.recordMissingAddress("s", "c", "reminder", 3L, "访问员未填写邮箱");
        GsMailLog log = captured();
        assertEquals("failed", log.getStatus());
        assertEquals("", log.getToAddress());
    }

    @Test
    void templatesArePlainTextAndKeepFieldsVerbatim() {
        GsMailTemplates.Info info = new GsMailTemplates.Info("品牌<b>A</b>", "门店\"X\"&", "路1号", new BigDecimal("120.50"),
            "第一轮", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        String body = GsMailTemplates.invitationBody(info, null, null);
        // 不做 HTML 转义，也不生成 HTML 标签：邮件以纯文本发送，字段原样出现
        assertTrue(body.contains("品牌<b>A</b>"));
        assertTrue(body.contains("120.5"));
        assertFalse(body.contains("&lt;"));
        assertFalse(body.toLowerCase().contains("<html"));
        assertTrue(body.endsWith("请登录访问员端，在“邀请”页面接受或拒绝。"));
        assertFalse(GsMailTemplates.invitationSubject(info).contains("\n"));
    }

    @ParameterizedTest
    @CsvSource({
        "'https://visitor.example.invalid/', 'https://visitor.example.invalid/#/invitations/19'",
        "'http://127.0.0.1:13144', 'http://127.0.0.1:13144/#/invitations/19'",
        "' ', '请登录访问员端，在“邀请”页面接受或拒绝。'"
    })
    void invitationUsesConfiguredVisitorOriginAndActualInvitationId(String origin, String lastLine) {
        GsMailService mail = mock(GsMailService.class);
        GsNotifyService notify = new GsNotifyService(mail, mock(SysTenantMapper.class), mock(GsRoundMapper.class), origin);
        GsVisitor visitor = new GsVisitor();
        visitor.setEmail("visitor@example.invalid");
        GsTask task = new GsTask();
        task.setTaskId(12L);
        task.setStoreName("验收门店");
        try (var tenant = mockStatic(TenantHelper.class)) {
            notify.invitation(visitor, task, new GsRound(), 19L, null);
        }

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mail).sendAfterCommit(eq(visitor.getEmail()), anyString(), body.capture(), eq("invitation"), eq(19L));
        assertTrue(body.getValue().contains("门店：验收门店"));
        assertTrue(body.getValue().endsWith("\n" + lastLine));
    }
}
