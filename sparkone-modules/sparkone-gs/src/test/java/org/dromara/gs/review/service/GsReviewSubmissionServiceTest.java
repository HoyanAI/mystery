package org.dromara.gs.review.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.gs.answer.GsSheetStatus;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.domain.GsAnswerSubmission;
import org.dromara.gs.answer.mapper.GsAnswerSubmissionMapper;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Tag("dev")
@Tag("prod")
class GsReviewSubmissionServiceTest {
    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsAnswerSubmission.class);
    }

    @Test
    void comparesOnlyConsecutiveSubmissionsIncludingChangedAttachmentsAndNewlyVisibleAnswers() {
        var mapper = mock(GsAnswerSubmissionMapper.class);
        var data = new GsReviewData(null, null, null, null, null, mapper);
        var sheet = new GsAnswerSheet();
        sheet.setSheetId(7L);
        sheet.setStatus(GsSheetStatus.SUBMITTED);
        sheet.setSubmitCount(1);
        assertTrue(data.changedQuestions(sheet).isEmpty());
        verifyNoInteractions(mapper);

        sheet.setSubmitCount(3);
        var before = snapshot(2, "原文", 22);
        var after = snapshot(3, "原文", 23);
        when(mapper.selectList(any())).thenReturn(List.of(after));
        assertTrue(data.changedQuestions(sheet).isEmpty());
        when(mapper.selectList(any())).thenReturn(List.of(after, before));
        assertEquals(Set.of("q_photo"), data.changedQuestions(sheet));

        before.setAnswers("{\"q_note\":\"原文\",\"q_old\":1,\"q_blank\":null}");
        after.setAnswers("{\"q_note\":\"新内容\",\"q_new\":2}");
        before.setAttachments("""
            [{"attachmentId":22,"questionKey":"q_photo"},{"attachmentId":23,"questionKey":"q_photo"}]
            """);
        after.setAttachments("""
            [{"attachmentId":23,"questionKey":"q_photo"},{"attachmentId":22,"questionKey":"q_photo"}]
            """);
        assertEquals(Set.of("q_note", "q_old", "q_new"), data.changedQuestions(sheet));
    }

    @Test
    void historyUsesEachSnapshotAndKeepsAnExplicitGapForAnOldSubmission() {
        var store = mock(GsObjectStore.class);
        when(store.mode()).thenReturn("local");
        var service = new GsReviewSubmissionService(null, null, null, null, null, null, store);
        var sheet = new GsAnswerSheet();
        sheet.setSheetId(11L);
        sheet.setVisitorId(12L);
        sheet.setVersionId(13L);
        sheet.setSubmitCount(3);
        var schema = QuestionnaireSchemaParser.parse("""
            [{"type":"gsModule","field":"m_1","title":"门店","children":[
              {"type":"input","field":"q_note","title":"观察","gs":{"kind":"textarea"}},
              {"type":"gsAttachment","field":"q_photo","title":"门头","gs":{"kind":"image"}}
            ]}]
            """);
        var result = service.history(sheet, "访问员甲", schema,
            List.of(snapshot(2, "第一次留存的原文", 22), snapshot(3, "补正后的原文", 23)),
            List.of(event("submit", 1, null), event("return", 2, "补门头"), event("submit", 2, null),
                event("return", 3, "照片模糊"), event("submit", 3, null)),
            Map.of(22L, attachment(22, GsAttachmentStatus.ARCHIVED), 23L, attachment(23, GsAttachmentStatus.ARCHIVED_CLEARED)));
        assertEquals(List.of(3, 2, 1), result.stream().map(r -> r.submitNo()).toList());
        var latest = result.get(0);
        assertEquals("补正后的原文", latest.answers().getFirst().value());
        assertTrue(latest.attachments().getFirst().cleared());
        assertNull(latest.attachments().getFirst().previewUrl());
        var prior = result.get(1);
        assertEquals("第一次留存的原文", prior.answers().getFirst().value());
        assertEquals("门头", prior.answers().getLast().title());
        assertEquals("照片模糊", prior.returnReason());
        assertEquals("/gs/review/attachments/22/content", prior.attachments().getFirst().previewUrl());
        var old = result.getLast();
        assertFalse(old.available());
        assertTrue(old.answers().isEmpty());
        assertEquals("补门头", old.returnReason());
        assertEquals(new Date(1000L), old.submittedAt());
    }

    private static GsAnswerSubmission snapshot(int n, String value, long attachmentId) {
        var row = new GsAnswerSubmission();
        row.setSubmitNo(n);
        row.setSubmittedAt(new Date(n * 1000L));
        row.setAnswers("{\"q_note\":\"" + value + "\"}");
        row.setAttachments("[{\"attachmentId\":" + attachmentId + ",\"questionKey\":\"q_photo\"}]");
        return row;
    }

    private static GsAuditLog event(String action, int n, String reason) {
        var row = new GsAuditLog();
        row.setAction(action);
        row.setOperTime(new Date(n * 1000L));
        row.setAfterValue("{\"submitCount\":" + n + "}");
        row.setReason(reason);
        return row;
    }

    private static GsAttachment attachment(long id, String status) {
        var row = new GsAttachment();
        row.setAttachmentId(id);
        row.setQuestionKey("q_photo");
        row.setFileName("门头.png");
        row.setFileSize(1L);
        row.setStatus(status);
        row.setStore("local");
        row.setObjectKey("test/" + id);
        return row;
    }
}
