package org.dromara.gs.review.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.StringValue;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.service.UserService;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.answer.GsSheetStatus;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.common.GsStaffGuard;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.dictation.mapper.GsDictationMapper;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.review.GsAuditFlow;
import org.dromara.gs.review.domain.vo.GsReviewTaskVo;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("dev")
@Tag("prod")
class GsReviewReturnsTest {
    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsAttachment.class);
    }

    private static GsAuditLog event(String action, String reason) {
        GsAuditLog log = new GsAuditLog();
        log.setAction(action);
        log.setOperator(13L);
        log.setOperTime(new Date());
        log.setReason(reason);
        log.setBeforeValue("{\"step\":\"qc\"}");
        log.setAfterValue("{\"step\":\"ck\"}");
        return log;
    }

    @Test
    void pendingOnlyForLatestTransitionAndCurrentStep() {
        var row = new GsReviewTaskVo();
        row.setStatus("scoring");
        row.setCurrentStep("ck");
        var steps = GsAuditFlow.defaultSteps();
        var second = event("return_step", "复核录音");
        var first = event("return_step", "核对照片");
        var flow = List.of(second, event("pass", null), first);
        var current = GsReviewReturns.pending(row, steps, flow);
        assertEquals("复核录音", current.reason());
        assertFalse(current.visitorCorrection());
        assertEquals("QC 终审", current.fromStepName());
        assertEquals("CK 评分", current.toStepName());
        assertEquals(second.getOperTime(), current.returnedAt());
        var history = GsReviewReturns.history(steps, flow, id -> "质检员");
        assertEquals(2, history.size());
        assertEquals("质检员", history.getFirst().operatorName());
        assertEquals("核对照片", history.getLast().reason());
        for (String next : List.of("enter_review", "pass", "return_visitor", "release", "release_batch")) {
            assertNull(GsReviewReturns.pending(row, steps, List.of(event(next, null), first)), next);
        }
        row.setCurrentStep("ck2");
        assertNull(GsReviewReturns.pending(row, steps, flow));
        row.setCurrentStep("ck");
        row.setStatus("qc");
        assertNull(GsReviewReturns.pending(row, steps, flow));
    }

    @Test
    void visitorCorrectionRequiresSuccessfulResubmissionOfTheLatestCkReturn() {
        var row = new GsReviewTaskVo();
        row.setVisitorId(81L);
        row.setStatus("rescoring");
        row.setCurrentStep("ck");
        row.setSubmitCount(2);
        var steps = GsAuditFlow.defaultSteps();
        var enter = event("enter_review", null);
        var submit = event("submit", null);
        submit.setBeforeValue("{\"visitorId\":81,\"status\":\"returned\"}");
        var old = event("return_visitor", "上次补正");
        var returned = event("return_visitor", "请补迎宾照片");
        old.setBeforeValue("{\"step\":\"ck\",\"status\":\"scoring\"}");
        returned.setBeforeValue(old.getBeforeValue());
        returned.setOperator(19L);
        var events = List.of(enter, submit, returned, enter, submit, old);
        var pending = GsReviewReturns.pending(row, steps, events);
        assertTrue(pending.visitorCorrection());
        assertEquals("请补迎宾照片", pending.reason());
        assertEquals("CK 评分", pending.fromStepName());
        row.setStatus("scoring");
        assertNull(GsReviewReturns.pending(row, steps, events));
        row.setStatus("rescoring");
        returned.setBeforeValue("{\"step\":\"ck\",\"status\":\"rescoring\"}");
        assertEquals(pending, GsReviewReturns.pending(row, steps, events));
        returned.setOperator(null);
        assertEquals(pending, GsReviewReturns.pending(row, steps, events));
        assertNull(GsReviewReturns.pending(row, steps, List.of(submit, returned)));
        assertNull(GsReviewReturns.pending(row, steps, List.of(returned, enter, submit, old)));
        assertNull(GsReviewReturns.pending(row, steps, List.of(event("pass", null), enter, submit, returned)));
        row.setVisitorId(82L);
        assertNull(GsReviewReturns.pending(row, steps, events));
        row.setVisitorId(81L);
        returned.setBeforeValue("{\"step\":\"qc\",\"status\":\"qc\"}");
        assertNull(GsReviewReturns.pending(row, steps, events));
        returned.setBeforeValue(old.getBeforeValue());
        submit.setBeforeValue("{\"visitorId\":81,\"status\":\"doing\"}");
        assertNull(GsReviewReturns.pending(row, steps, events));
    }

    @Test
    void historyKeepsSameVisitorCorrectionsSeparateFromReassignedSheets() {
        var first = event("pass", null);
        first.setOperator(41L);
        var second = event("pass", null);
        second.setOperator(42L);
        var submit = event("submit", null);
        submit.setBeforeValue("{\"visitorId\":81}");
        var otherSubmit = event("submit", null);
        otherSubmit.setBeforeValue("{\"visitorId\":82}");
        var returned = event("return_step", "核对原始录音");
        var correction = event("return_visitor", null);
        var log = List.of(returned, second, submit, correction, returned, first, submit);
        var original = GsReviewReturns.sheetFlow(81L, log);
        assertEquals(List.of(returned, second, correction, returned, first), original);
        var entered = event("enter_review", null);
        var changed = GsReviewReturns.sheetFlow(82L, List.of(entered, otherSubmit, first, submit));
        assertEquals(List.of(entered), changed);
        assertTrue(GsReviewReturns.sheetFlow(82L, log).isEmpty());
    }

    @Test
    void detailKeepsInternalReasonsSeparateFromVisitorSubmissionAndHidesThemFromNonStaff() {
        var data = mock(GsReviewData.class);
        var returns = mock(GsReviewReturns.class);
        var users = mock(UserService.class);
        var service = new GsReviewService(data, null, null, mock(GsVisitorMapper.class), null, null,
            mock(GsAttachmentMapper.class), mock(GsDictationMapper.class), null, null, null, null, null, null, users, returns);
        var task = new GsTask();
        task.setTaskId(9L);
        task.setVisitorId(77L);
        task.setVersionId(4L);
        task.setStatus("scoring");
        task.setCurrentStep("ck");
        var sheet = new GsAnswerSheet();
        sheet.setSheetId(7L);
        sheet.setStatus(GsSheetStatus.SUBMITTED);
        sheet.setSubmitCount(1);
        when(data.requireTask(9L)).thenReturn(task);
        when(data.sheetOf(task)).thenReturn(sheet);
        when(data.version(4L)).thenReturn(new GsReviewData.VersionInfo(4L,
            QuestionnaireSchemaParser.parse(QuestionnaireJson.read("[]")), "pass_rate"));
        var submit = event("submit", null);
        submit.setBeforeValue("{\"visitorId\":77}");
        var pass = event("pass", null);
        pass.setOperator(19L);
        when(returns.flow(List.of(9L))).thenReturn(Map.of(9L, List.of(event("return_step", "核对原始录音"), pass, submit)));
        when(users.selectNicknameById(13L)).thenReturn("质检甲");
        try (var tenant = mockStatic(GsTenantGuard.class); var staff = mockStatic(GsStaffGuard.class);
             var login = mockStatic(LoginHelper.class); var permissions = mockStatic(StpUtil.class)) {
            var external = service.detail(9L);
            assertTrue(external.getReturnHistory().isEmpty());
            assertNull(external.getTask().getPendingReturn());
            verifyNoInteractions(returns);
            staff.when(GsStaffGuard::isInternalStaff).thenReturn(true);
            permissions.when(() -> StpUtil.hasPermission("gs:review:judge")).thenReturn(true);
            login.when(LoginHelper::getUserId).thenReturn(19L);
            var detail = service.detail(9L);
            assertFalse(detail.getTask().isCkReadOnly());
            assertEquals(1, detail.getTask().getSubmitCount());
            assertNull(detail.getTask().getReturnReason());
            assertEquals("核对原始录音", detail.getTask().getPendingReturn().reason());
            assertEquals(detail.getReturnHistory().getFirst(), detail.getTask().getPendingReturn());
            login.when(LoginHelper::getUserId).thenReturn(20L);
            var other = service.detail(9L);
            assertFalse(other.getTask().isCkReadOnly());
            assertEquals(detail.getTask().getPendingReturn(), other.getTask().getPendingReturn());
            assertFalse(other.getReturnTargets().isEmpty());
            permissions.when(() -> StpUtil.hasPermission("gs:review:judge")).thenReturn(false);
            var viewer = service.detail(9L);
            assertTrue(viewer.getTask().isCkReadOnly());
            assertNull(viewer.getTask().getPendingReturn());
            assertTrue(viewer.getReturnTargets().isEmpty());
            assertEquals(1, viewer.getReturnHistory().size());
            tenant.verify(GsTenantGuard::requireBrandTenant, times(4));
        }
    }

    @Test
    void pendingCountAndFilterApplyTenantToTaskAndEveryAuditQuery() {
        var interceptor = new TenantLineInnerInterceptor(() -> new StringValue("000123"));
        String sql = interceptor.parserSingle("select count(*) from gs_task where status = 'scoring' and exists ("
            + GsReviewReturns.INTERNAL_RETURN + ")", null);
        assertTrue(sql.contains("a.tenant_id = '000123'"), sql);
        assertTrue(sql.contains("n.tenant_id = '000123'"), sql);
        assertFalse(sql.contains("operator"), sql);
        assertEquals(3, sql.split("tenant_id = '000123'", -1).length - 1, sql);
        assertFalse(sql.contains("'judge'"), sql);
    }
}
