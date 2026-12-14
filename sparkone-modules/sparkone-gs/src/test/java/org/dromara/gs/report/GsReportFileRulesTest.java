package org.dromara.gs.report;

import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 上传报告：格式、大小、文件头校验与发布、撤下的状态条件
 */
@Tag("dev")
@Tag("prod")
class GsReportFileRulesTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1'};
    private static final byte[] ZIP = {0x50, 0x4B, 0x03, 0x04, 0, 0};
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D};

    @Test
    void acceptedFormats() {
        assertEquals("pdf", GsReportFileRules.validateFile("报告.PDF", 100, PDF));
        assertEquals("docx", GsReportFileRules.validateFile("a.docx", 100, ZIP));
        assertEquals("xlsx", GsReportFileRules.validateFile("a.xlsx", 100, ZIP));
        assertEquals("pptx", GsReportFileRules.validateFile("a.pptx", 100, ZIP));
        assertEquals("jpg", GsReportFileRules.validateFile("a.jpeg", 100, JPG));
        assertEquals("png", GsReportFileRules.validateFile("a.png", 100, PNG));
    }

    @Test
    void rejectsBadExtensionSizeAndHeader() {
        assertThrows(ServiceException.class, () -> GsReportFileRules.validateFile("a.exe", 100, PDF));
        assertThrows(ServiceException.class, () -> GsReportFileRules.validateFile("noext", 100, PDF));
        assertThrows(ServiceException.class, () -> GsReportFileRules.validateFile(null, 100, PDF));
        assertThrows(ServiceException.class, () -> GsReportFileRules.validateFile("a.pdf", 0, PDF));
        assertThrows(ServiceException.class,
            () -> GsReportFileRules.validateFile("a.pdf", GsReportFileRules.MAX_FILE_SIZE + 1, PDF));
        assertDoesNotThrow(() -> GsReportFileRules.validateFile("a.pdf", GsReportFileRules.MAX_FILE_SIZE, PDF));
        // 扩展名与文件头不一致
        assertThrows(ServiceException.class, () -> GsReportFileRules.validateFile("a.pdf", 100, ZIP));
        assertThrows(ServiceException.class, () -> GsReportFileRules.validateFile("a.docx", 100, PDF));
        assertThrows(ServiceException.class, () -> GsReportFileRules.validateFile("a.png", 100, JPG));
        assertThrows(ServiceException.class, () -> GsReportFileRules.validateFile("a.jpg", 100, new byte[0]));
    }

    @Test
    void contentTypeFollowsExtension() {
        assertEquals("application/pdf", GsReportFileRules.contentTypeOf("pdf"));
        assertEquals("image/jpeg", GsReportFileRules.contentTypeOf("jpg"));
        assertTrue(GsReportFileRules.previewable("application/pdf"));
        assertFalse(GsReportFileRules.previewable(GsReportFileRules.contentTypeOf("docx")));
    }

    @Test
    void titleIsRequiredAndBounded() {
        assertEquals("单店报告", GsReportFileRules.normalizeTitle("  单店报告 "));
        assertThrows(ServiceException.class, () -> GsReportFileRules.normalizeTitle("  "));
        assertThrows(ServiceException.class, () -> GsReportFileRules.normalizeTitle(null));
        assertThrows(ServiceException.class, () -> GsReportFileRules.normalizeTitle("x".repeat(201)));
    }

    @Test
    void publishRequiresReleasedTask() {
        assertDoesNotThrow(() -> GsReportFileRules.requirePublishable("released", GsReportFileStatus.DRAFT, 1));
        assertDoesNotThrow(() -> GsReportFileRules.requirePublishable("released", GsReportFileStatus.WITHDRAWN, 2));
        for (String taskStatus : new String[] {"scoring", "qc", "returned", "doing", "cancelled", null}) {
            ServiceException e = assertThrows(ServiceException.class,
                () -> GsReportFileRules.requirePublishable(taskStatus, GsReportFileStatus.DRAFT, 1));
            assertEquals("任务放行后才能发布报告", e.getMessage());
        }
    }

    @Test
    void publishRejectsPublishedOrEmpty() {
        assertThrows(ServiceException.class,
            () -> GsReportFileRules.requirePublishable("released", GsReportFileStatus.PUBLISHED, 1));
        assertThrows(ServiceException.class,
            () -> GsReportFileRules.requirePublishable("released", GsReportFileStatus.DRAFT, 0));
        assertThrows(ServiceException.class,
            () -> GsReportFileRules.requirePublishable("released", GsReportFileStatus.DRAFT, null));
    }

    @Test
    void withdrawOnlyPublished() {
        assertDoesNotThrow(() -> GsReportFileRules.requireWithdrawable(GsReportFileStatus.PUBLISHED));
        assertThrows(ServiceException.class, () -> GsReportFileRules.requireWithdrawable(GsReportFileStatus.DRAFT));
        assertThrows(ServiceException.class, () -> GsReportFileRules.requireWithdrawable(GsReportFileStatus.WITHDRAWN));
    }

    @Test
    void newVersionGoesBackToDraft() {
        assertEquals(GsReportFileStatus.DRAFT, GsReportFileRules.statusAfterUpload());
    }

    @Test
    void objectKeyFormat() {
        assertEquals("gs/000123/55/report/77/2.pdf", GsReportFileRules.objectKey("000123", 55L, 77L, 2, "pdf"));
    }
}
