package org.dromara.gs.review.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.GsSheetStatus;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.dictation.mapper.GsDictationMapper;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Tag("dev")
@Tag("prod")
class GsReviewDraftTest {
    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsAttachment.class);
    }


    private static final String SCHEMA = """
        [{"type":"gsModule","field":"arrival","title":"到店","children":[
          {"type":"gsAttachment","field":"front","title":"门头","gs":{"kind":"image"}}
        ]}]
        """;

    private final GsReviewData data = mock(GsReviewData.class);
    private final GsAttachmentMapper attachments = mock(GsAttachmentMapper.class);
    private final GsObjectStore store = mock(GsObjectStore.class);
    private final GsReviewService service = new GsReviewService(data, null, null, mock(GsVisitorMapper.class), null, null,
        attachments, mock(GsDictationMapper.class), store, null, null, null, null, null, null, null);

    @Test
    void returnsDraftAndLocalAttachmentForCurrentVisitorWithoutReviewActions() {
        GsTask task = task(GsTaskStatus.DOING);
        GsAnswerSheet sheet = new GsAnswerSheet();
        sheet.setSheetId(38L);
        sheet.setVisitorId(task.getVisitorId());
        sheet.setStatus(GsSheetStatus.DRAFT);
        when(data.requireTask(1L)).thenReturn(task);
        when(data.sheetOf(task)).thenReturn(sheet);
        when(data.version(task.getVersionId())).thenReturn(new GsReviewData.VersionInfo(task.getVersionId(),
            QuestionnaireSchemaParser.parse(QuestionnaireJson.read(SCHEMA)), "pass_rate"));
        GsAttachment photo = new GsAttachment();
        photo.setAttachmentId(19L);
        photo.setSheetId(sheet.getSheetId());
        photo.setQuestionKey("front");
        photo.setStatus(GsAttachmentStatus.SAVED);
        photo.setStore("local");
        when(store.mode()).thenReturn("local");
        when(attachments.selectList(any())).thenReturn(List.of(photo));

        try (var guard = mockStatic(GsTenantGuard.class)) {
            var draft = service.draftDetail(task.getTaskId());
            guard.verify(GsTenantGuard::requireBrandTenant);
            assertEquals(task.getVisitorId(), draft.getTask().getVisitorId());
            assertNull(draft.getCurrentStep());
            assertEquals("/gs/review/attachments/19/content", draft.getQuestions().getFirst().getAttachments().getFirst().getPreviewUrl());
        }
    }

    @Test
    void newVisitorWithNoSheetGetsEmptyDraftAndNormalReviewStillRejectsMissingSheet() {
        GsTask task = task(GsTaskStatus.READY);
        when(data.requireTask(task.getTaskId())).thenReturn(task);
        try (var ignored = mockStatic(GsTenantGuard.class)) {
            assertNull(service.draftDetail(task.getTaskId()));
            assertThrows(ServiceException.class, () -> service.detail(task.getTaskId()));
        }
        verify(attachments, never()).selectList(any());
    }

    @Test
    void submittedTaskCannotOpenAsDraft() {
        GsTask task = task(GsTaskStatus.SCORING);
        when(data.requireTask(task.getTaskId())).thenReturn(task);
        try (var ignored = mockStatic(GsTenantGuard.class)) {
            assertNull(service.draftDetail(task.getTaskId()));
        }
        verify(data, never()).sheetOf(any());
    }

    private static GsTask task(String status) {
        GsTask task = new GsTask();
        task.setTaskId(1L);
        task.setVersionId(5L);
        task.setVisitorId(21L);
        task.setStatus(status);
        return task;
    }
}
