package org.dromara.gs.review.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.service.UserService;
import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.answer.GsSheetStatus;
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerItemMapper;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsStaffGuard;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.dictation.mapper.GsDictationMapper;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.review.domain.bo.GsReturnBo;
import org.dromara.gs.review.mapper.GsReportVersionMapper;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Tag("dev")
@Tag("prod")
class GsReviewReturnDisabledVisitorTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsAnswerSheet.class);
    }

    @Test
    void lateReturnKeepsReasonAndMovesDisabledVisitorsTaskBackToDispatch() {
        GsReviewData data = mock(GsReviewData.class);
        GsVisitorMapper visitors = mock(GsVisitorMapper.class);
        GsAnswerSheetMapper sheets = mock(GsAnswerSheetMapper.class);
        GsAnswerItemMapper items = mock(GsAnswerItemMapper.class);
        GsTaskTransitionService transition = mock(GsTaskTransitionService.class);
        GsAuditLogService audit = mock(GsAuditLogService.class);
        GsNotifyService notify = mock(GsNotifyService.class);
        GsReviewService service = new GsReviewService(data, mock(GsTaskMapper.class), mock(GsRoundMapper.class), visitors,
            items, sheets, mock(GsAttachmentMapper.class), mock(GsDictationMapper.class),
            mock(GsObjectStore.class), transition, audit, notify, mock(GsReleaseService.class),
            mock(GsReportVersionMapper.class), mock(UserService.class), mock(GsReviewReturns.class));
        GsTask task = new GsTask();
        task.setStatus(GsTaskStatus.SCORING);
        task.setCurrentStep("ck");
        task.setTaskId(7L);
        task.setVersionId(10L);
        task.setVisitorId(8L);
        GsAnswerSheet sheet = new GsAnswerSheet();
        sheet.setSheetId(9L);
        GsVisitor disabled = new GsVisitor();
        disabled.setStatus(GsVisitorConstants.STATUS_DISABLED);
        when(data.lockTask(7L)).thenReturn(task);
        when(data.sheetOf(task)).thenReturn(sheet);
        var schema = QuestionnaireSchemaParser.parse("""
            [{"type":"gsModule","field":"arrival","title":"到店","children":[
              {"type":"radio","field":"entered","title":"是否进店","gs":{"kind":"single","jumps":{"no":"front"}}},
              {"type":"input","field":"greeting","title":"迎宾用语","gs":{"kind":"text"}},
              {"type":"gsAttachment","field":"front","title":"门头","gs":{"kind":"image"}},
              {"type":"input","field":"internal","title":"内部题","gs":{"kind":"text","hiddenFromVisitor":true}}
            ]}]
            """);
        when(data.version(10L)).thenReturn(new GsReviewData.VersionInfo(10L, schema, "pass_rate"));
        GsAnswerItem original = new GsAnswerItem();
        original.setQuestionKey("entered");
        original.setLayer(GsAnswerLayer.VISITOR);
        original.setValue("\"no\"");
        GsAnswerItem judgement = new GsAnswerItem();
        judgement.setQuestionKey("entered");
        judgement.setLayer(GsAnswerLayer.CK);
        judgement.setValue("{\"value\":\"yes\"}");
        when(data.itemsBySheet(List.of(9L))).thenReturn(Map.of(9L, List.of(original, judgement)));
        when(sheets.update(any(), any())).thenReturn(1);
        when(visitors.selectById(8L)).thenReturn(disabled);
        GsReturnBo back = new GsReturnBo();
        back.setTarget("visitor");
        back.setStep("ck");
        back.setReason("门头照不清楚");

        try (var guard = mockStatic(GsTenantGuard.class); var staff = mockStatic(GsStaffGuard.class);
             var permissions = mockStatic(StpUtil.class)) {
            permissions.when(() -> StpUtil.hasPermission("gs:review:judge")).thenReturn(true);
            assertThrows(ServiceException.class, () -> service.returnTask(7L, back));
            for (String invalid : List.of("greeting", "internal", "unknown")) {
                back.setQuestionKeys(List.of("front", invalid));
                assertThrows(ServiceException.class, () -> service.returnTask(7L, back));
            }
            verifyNoInteractions(sheets, items, transition, visitors, audit, notify);
            back.setQuestionKeys(List.of("front", "entered"));
            service.returnTask(7L, back);
        }

        var order = inOrder(sheets, transition, visitors, audit);
        order.verify(sheets).update(any(), any());
        order.verify(transition).moveReview(task, GsTaskStatus.RETURNED, null, null, null, "return_visitor", "门头照不清楚");
        order.verify(visitors).update(any(), any());
        order.verify(audit).record(GsAuditLogService.BIZ_SHEET, 9L, "return", Map.of("status", GsSheetStatus.SUBMITTED),
            Map.of("status", GsSheetStatus.RETURNED, "questionKeys", List.of("front", "entered")), "门头照不清楚");
        order.verify(transition).withdrawAfterDeactivation(task, "退回访问员时账号已停用：门头照不清楚");
        verifyNoInteractions(items, notify);
    }
}
