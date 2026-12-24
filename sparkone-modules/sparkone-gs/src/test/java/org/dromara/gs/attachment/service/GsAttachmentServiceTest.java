package org.dromara.gs.attachment.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.service.GsAppTaskAccess;
import org.dromara.gs.answer.service.GsAnswerSubmissions;
import org.dromara.gs.attachment.GsAttachmentRules;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.domain.bo.GsAttachmentCompleteBo;
import org.dromara.gs.attachment.domain.bo.GsAttachmentInitBo;
import org.dromara.gs.attachment.domain.vo.GsAttachmentInitVo;
import org.dromara.gs.attachment.domain.vo.GsAttachmentVo;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.dictation.mapper.GsDictationMapper;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.task.domain.GsTask;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 附件服务：complete 分片缺失与 merging 重试、数量上限与同文件复用
 */
@Tag("dev")
@Tag("prod")
class GsAttachmentServiceTest {

    private static final long VISITOR = 7L;
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0, 0, 0, 0};

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsAttachment.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsAnswerSheet.class);
    }

    private final GsAttachmentMapper attachmentMapper = mock(GsAttachmentMapper.class);
    private final GsAnswerSheet sheet = new GsAnswerSheet();
    private final GsAppTaskAccess access = mock(GsAppTaskAccess.class);
    private final GsObjectStore store = mock(GsObjectStore.class);
    private final GsAnswerSubmissions submissions = mock(GsAnswerSubmissions.class);
    private GsAttachmentService service;
    private final GsTask task = new GsTask();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        service = spy(new GsAttachmentService(attachmentMapper, access, store, submissions));
        task.setTaskId(1L);
        task.setTenantId("000001");
        task.setVersionId(5L);
        task.setVisitorId(VISITOR);
        task.setStatus("doing");
        when(store.mode()).thenReturn("local");
        when(access.requireOwnedTask(1L)).thenReturn(task);
        when(access.write(eq(1L), any())).thenAnswer(inv ->
            ((Function<GsAppTaskAccess.Locked, Object>) inv.getArgument(1)).apply(new GsAppTaskAccess.Locked(task, VISITOR)));
        when(access.read(any(), any())).thenAnswer(inv -> ((Supplier<Object>) inv.getArgument(1)).get());
        sheet.setSheetId(10L);
        sheet.setVisitorId(VISITOR);
        sheet.setStatus("draft");
        when(access.findSheet(1L, VISITOR)).thenReturn(sheet);
        when(access.ensureSheet(any())).thenReturn(sheet);
        stubSchema(2);
        when(access.requireCurrentQuestion(task, sheet, "q_img")).thenCallRealMethod();
    }

    private static GsAttachment attachment(String status, int partCount, long size) {
        GsAttachment a = new GsAttachment();
        a.setAttachmentId(99L);
        a.setSheetId(10L);
        a.setTaskId(1L);
        a.setVisitorId(VISITOR);
        a.setQuestionKey("q_img");
        a.setFileName("a.png");
        a.setContentType("image/png");
        a.setFileSize(size);
        a.setPartSize(8);
        a.setPartCount(partCount);
        a.setObjectKey("gs/000001/1/99/file.png");
        a.setUploadId("0".repeat(32));
        a.setStore("local");
        a.setStatus(status);
        return a;
    }

    private void stubOwned(GsAttachment a) {
        doReturn(a).when(service).requireOwned(99L);
        when(attachmentMapper.selectOne(any(Wrapper.class), eq(false))).thenReturn(a);
    }

    @Test
    void visitorPreviewRechecksSubmissionEvenWithAnExistingUrl() {
        GsAttachment file = attachment(GsAttachmentStatus.SAVED, 1, 8);
        stubOwned(file);
        for (String mode : List.of("local", "s3")) {
            file.setStore(mode);
            when(store.mode()).thenReturn(mode);
            assertEquals("/gs/m/attachments/99/content", service.toVo(file).getPreviewUrl());
            assertEquals(file, service.requirePreview(99L));
        }
        verify(store, never()).presignDownload(any(), any());
        for (String status : List.of("scoring", "rescoring", "qc", "released")) {
            task.setStatus(status);
            assertEquals(403, assertThrows(ServiceException.class, () -> service.requirePreview(99L)).getCode());
            assertEquals(403, assertThrows(ServiceException.class, () -> service.state(99L)).getCode());
        }
    }

    @Test
    void lockedQuestionRejectsOldPreviewAndAllUploadOperations() {
        GsAttachment file = attachment(GsAttachmentStatus.SAVED, 1, 8);
        stubOwned(file);
        assertEquals(file, service.requirePreview(99L));
        sheet.setPendingQuestions("[]");
        assertThrows(ServiceException.class, () -> service.requirePreview(99L));
        assertThrows(ServiceException.class, () -> service.state(99L));
        assertThrows(ServiceException.class, () -> service.delete(99L));
        assertThrows(ServiceException.class, () -> service.complete(99L, new GsAttachmentCompleteBo()));
        file.setStatus(GsAttachmentStatus.UPLOADING);
        assertThrows(ServiceException.class, () -> service.init(initBo()));
        assertThrows(ServiceException.class, () -> service.requireWritableUploading(99L));
        assertThrows(ServiceException.class, () -> service.complete(99L, new GsAttachmentCompleteBo()));
        verify(store, never()).initiate(anyString(), anyString());
        verify(store, never()).listParts(anyString(), anyString());
        verify(store, never()).delete(anyString());
        verify(attachmentMapper, never()).update(any(), any(Wrapper.class));
    }

    @Test
    void skippedAttachmentsLeaveCurrentSheetWithoutDeletingHistory() {
        service.archiveSkipped(sheet, Set.of());
        verify(attachmentMapper, never()).update(any(), any(Wrapper.class));
        service.archiveSkipped(sheet, Set.of("q_img"));
        ArgumentCaptor<LambdaUpdateWrapper<GsAttachment>> update = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(attachmentMapper, times(2)).update(any(), update.capture());
        for (var change : update.getAllValues()) {
            change.getSqlSegment();
            var values = change.getParamNameValuePairs().values();
            assertTrue(values.containsAll(List.of(10L, VISITOR, "q_img")));
            assertTrue(values.containsAll(List.of(GsAttachmentStatus.SAVED, GsAttachmentStatus.ARCHIVED))
                || values.containsAll(List.of(GsAttachmentStatus.CLEARED, GsAttachmentStatus.ARCHIVED_CLEARED)));
        }
        verify(store, never()).delete(anyString());
    }

    // ------------------------------------------------------------ complete

    @Test
    void completeListsMissingPartsAndDoesNotMerge() {
        GsAttachment a = attachment(GsAttachmentStatus.UPLOADING, 3, 8 + 8 + 4);
        stubOwned(a);
        when(store.exists(a.getObjectKey())).thenReturn(false);
        when(store.listParts(a.getObjectKey(), a.getUploadId())).thenReturn(List.of(
            new GsObjectStore.StoredPart(1, "e1", 8), new GsObjectStore.StoredPart(3, "e3", 4)));
        ServiceException e = assertThrows(ServiceException.class, () -> service.complete(99L, new GsAttachmentCompleteBo()));
        assertTrue(e.getMessage().contains("[2]"), e.getMessage());
        verify(store, never()).complete(anyString(), anyString(), any());
        verify(attachmentMapper, never()).update(any(), any(Wrapper.class));
    }

    @Test
    void completeRejectsWrongPartSize() {
        GsAttachment a = attachment(GsAttachmentStatus.UPLOADING, 2, 8 + 4);
        stubOwned(a);
        when(store.listParts(a.getObjectKey(), a.getUploadId())).thenReturn(List.of(
            new GsObjectStore.StoredPart(1, "e1", 8), new GsObjectStore.StoredPart(2, "e2", 5)));
        assertThrows(ServiceException.class, () -> service.complete(99L, null == null ? new GsAttachmentCompleteBo() : null));
        verify(store, never()).complete(anyString(), anyString(), any());
    }

    @Test
    void completeFlipsToMergingInLockThenMergesOutsideAndSaves() {
        GsAttachment a = attachment(GsAttachmentStatus.UPLOADING, 2, 8 + 4);
        stubOwned(a);
        when(store.exists(a.getObjectKey())).thenReturn(false);
        List<GsObjectStore.StoredPart> parts = List.of(
            new GsObjectStore.StoredPart(1, "e1", 8), new GsObjectStore.StoredPart(2, "e2", 4));
        when(store.listParts(a.getObjectKey(), a.getUploadId())).thenReturn(parts);
        when(store.readHead(eq(a.getObjectKey()), org.mockito.ArgumentMatchers.anyInt())).thenReturn(PNG);
        when(attachmentMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        GsAttachmentVo vo = service.complete(99L, new GsAttachmentCompleteBo());
        assertEquals(GsAttachmentStatus.SAVED, vo.getStatus());
        verify(store).complete(a.getObjectKey(), a.getUploadId(), parts);
        // 一次置 merging（锁内），一次收尾为 saved（带 merging 条件）
        verify(attachmentMapper, times(2)).update(any(), any(Wrapper.class));
    }

    @Test
    void mergingRetryWithExistingObjectSkipsMergeAndFinishes() {
        GsAttachment a = attachment(GsAttachmentStatus.MERGING, 2, 8 + 4);
        stubOwned(a);
        when(store.exists(a.getObjectKey())).thenReturn(true);
        when(store.readHead(eq(a.getObjectKey()), org.mockito.ArgumentMatchers.anyInt())).thenReturn(PNG);
        when(attachmentMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        GsAttachmentVo vo = service.complete(99L, new GsAttachmentCompleteBo());
        assertEquals(GsAttachmentStatus.SAVED, vo.getStatus());
        verify(store, never()).complete(anyString(), anyString(), any());
        verify(store, never()).listParts(anyString(), anyString());
        // 只有收尾那一次更新
        verify(attachmentMapper, times(1)).update(any(), any(Wrapper.class));
    }

    @Test
    void mergingRetryWithoutObjectMergesAgain() {
        GsAttachment a = attachment(GsAttachmentStatus.MERGING, 1, 4);
        stubOwned(a);
        when(store.exists(a.getObjectKey())).thenReturn(false);
        List<GsObjectStore.StoredPart> parts = List.of(new GsObjectStore.StoredPart(1, "e1", 4));
        when(store.listParts(a.getObjectKey(), a.getUploadId())).thenReturn(parts);
        when(store.readHead(eq(a.getObjectKey()), org.mockito.ArgumentMatchers.anyInt())).thenReturn(PNG);
        when(attachmentMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        service.complete(99L, new GsAttachmentCompleteBo());
        verify(store).complete(a.getObjectKey(), a.getUploadId(), parts);
    }

    @Test
    void uploadGoneButObjectExistsIsTreatedAsMerged() {
        GsAttachment a = attachment(GsAttachmentStatus.UPLOADING, 1, 4);
        stubOwned(a);
        // 第一次（锁内校验）对象不在，列分片时报“上传不存在”，再查对象已存在
        when(store.exists(a.getObjectKey())).thenReturn(false, true, true);
        RuntimeException gone = new RuntimeException("NoSuchUpload");
        when(store.listParts(a.getObjectKey(), a.getUploadId())).thenThrow(gone);
        when(store.isUploadGone(gone)).thenReturn(true);
        when(store.readHead(eq(a.getObjectKey()), org.mockito.ArgumentMatchers.anyInt())).thenReturn(PNG);
        when(attachmentMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        GsAttachmentVo vo = service.complete(99L, new GsAttachmentCompleteBo());
        assertEquals(GsAttachmentStatus.SAVED, vo.getStatus());
        verify(store, never()).complete(anyString(), anyString(), any());
    }

    @Test
    void headerMismatchDeletesObjectMarksClearedAndFails() {
        GsAttachment a = attachment(GsAttachmentStatus.MERGING, 1, 4);
        stubOwned(a);
        when(store.exists(a.getObjectKey())).thenReturn(true);
        when(store.readHead(eq(a.getObjectKey()), org.mockito.ArgumentMatchers.anyInt()))
            .thenReturn(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0});
        when(attachmentMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        assertThrows(ServiceException.class, () -> service.complete(99L, new GsAttachmentCompleteBo()));
        verify(store).delete(a.getObjectKey());
        verify(attachmentMapper, times(1)).update(any(), any(Wrapper.class));
    }

    @Test
    void savedAttachmentCompleteIsIdempotent() {
        GsAttachment a = attachment(GsAttachmentStatus.SAVED, 1, 4);
        stubOwned(a);
        GsAttachmentVo vo = service.complete(99L, new GsAttachmentCompleteBo());
        assertEquals(GsAttachmentStatus.SAVED, vo.getStatus());
        verify(store, never()).complete(anyString(), anyString(), any());
        verify(attachmentMapper, never()).update(any(), any(Wrapper.class));
    }

    @Test
    void replacingAReferencedAttachmentRetainsItsOriginalObject() {
        GsAttachment a = attachment(GsAttachmentStatus.SAVED, 1, 4);
        stubOwned(a);
        when(submissions.references(a)).thenReturn(true);
        when(attachmentMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        service.delete(a.getAttachmentId());

        verify(store, never()).delete(anyString());
        assertUpdatedStatus(GsAttachmentStatus.ARCHIVED);
    }

    @Test
    void archivedAttachmentExpiryRemovesObjectWithoutReturningToCurrentAttachments() {
        GsAttachment a = attachment(GsAttachmentStatus.ARCHIVED, 1, 4);
        when(attachmentMapper.update(any(), any(Wrapper.class))).thenReturn(1);
        var cleanup = new GsRetentionCleanupService(attachmentMapper, mock(GsDictationMapper.class), store, 6);

        assertEquals(1, (Integer) ReflectionTestUtils.invokeMethod(cleanup, "clearAttachment", a));
        verify(store).delete(a.getObjectKey());
        assertUpdatedStatus(GsAttachmentStatus.ARCHIVED_CLEARED);
    }

    private void assertUpdatedStatus(String status) {
        ArgumentCaptor<LambdaUpdateWrapper<GsAttachment>> update = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(attachmentMapper).update(any(), update.capture());
        assertTrue(update.getValue().getParamNameValuePairs().containsValue(status));
    }

    // ------------------------------------------------------------ init

    private void stubSchema(int max) {
        String q = "{\"type\":\"gsAttachment\",\"field\":\"q_img\",\"title\":\"门头\",\"gs\":{\"kind\":\"image\",\"max\":" + max + "}}";
        var schema = QuestionnaireSchemaParser.parse(QuestionnaireJson.read(
            "[{\"type\":\"gsModule\",\"field\":\"m_1\",\"title\":\"模块\",\"children\":[" + q + "]}]"));
        when(access.visibleSchema(5L)).thenReturn(new GsAppTaskAccess.Visible(5L, null, schema, schema));
    }

    private static GsAttachmentInitBo initBo() {
        GsAttachmentInitBo bo = new GsAttachmentInitBo();
        bo.setTaskId(1L);
        bo.setQuestionKey("q_img");
        bo.setFileName("a.png");
        bo.setFileSize(20L);
        bo.setContentType("image/png");
        return bo;
    }

    @Test
    void initReusesSameNameAndSizeUploadingRecordWithoutNewQuota() {
        stubSchema(2);
        GsAttachment existing = attachment(GsAttachmentStatus.UPLOADING, 3, 20);
        when(attachmentMapper.selectOne(any(Wrapper.class), eq(false))).thenReturn(existing);
        GsAttachmentInitVo vo = service.init(initBo());
        assertEquals(99L, vo.getAttachmentId());
        assertEquals(3, vo.getPartCount());
        verify(attachmentMapper, never()).selectCount(any(Wrapper.class));
        verify(store, never()).initiate(anyString(), anyString());
        verify(attachmentMapper, never()).insert(any(GsAttachment.class));
    }

    @Test
    void initEnforcesMaxCountIncludingUploading() {
        stubSchema(2);
        when(attachmentMapper.selectOne(any(Wrapper.class), eq(false))).thenReturn(null);
        when(attachmentMapper.selectCount(any(Wrapper.class))).thenReturn(2L);
        ServiceException e = assertThrows(ServiceException.class, () -> service.init(initBo()));
        assertTrue(e.getMessage().contains("最多上传 2"), e.getMessage());
        verify(store, never()).initiate(anyString(), anyString());
    }

    @Test
    void initCreatesRecordUnderQuota() {
        stubSchema(2);
        when(attachmentMapper.selectOne(any(Wrapper.class), eq(false))).thenReturn(null);
        when(attachmentMapper.selectCount(any(Wrapper.class))).thenReturn(1L);
        when(store.initiate(anyString(), eq("image/png"))).thenReturn("0".repeat(32));
        GsAttachmentInitBo bo = initBo();
        bo.setFileSize((long) GsAttachmentRules.PART_SIZE + 1);
        GsAttachmentInitVo vo = service.init(bo);
        assertEquals(2, vo.getPartCount());
        assertEquals(GsAttachmentRules.PART_SIZE, vo.getPartSize());
        ArgumentCaptor<GsAttachment> cap = ArgumentCaptor.forClass(GsAttachment.class);
        verify(attachmentMapper).insert(cap.capture());
        assertTrue(cap.getValue().getObjectKey().matches("gs/000001/1/\\d+/file\\.png"), cap.getValue().getObjectKey());
        assertEquals(GsAttachmentStatus.UPLOADING, cap.getValue().getStatus());
    }

    @Test
    void initDefaultMaxIsNineWhenNotConfigured() {
        String q = "{\"type\":\"gsAttachment\",\"field\":\"q_img\",\"title\":\"门头\",\"gs\":{\"kind\":\"image\"}}";
        var schema = QuestionnaireSchemaParser.parse(QuestionnaireJson.read(
            "[{\"type\":\"gsModule\",\"field\":\"m_1\",\"title\":\"模块\",\"children\":[" + q + "]}]"));
        when(access.visibleSchema(5L)).thenReturn(new GsAppTaskAccess.Visible(5L, null, schema, schema));
        when(attachmentMapper.selectOne(any(Wrapper.class), eq(false))).thenReturn(null);
        when(attachmentMapper.selectCount(any(Wrapper.class))).thenReturn(9L);
        ServiceException e = assertThrows(ServiceException.class, () -> service.init(initBo()));
        assertTrue(e.getMessage().contains("最多上传 9"), e.getMessage());
    }
}
