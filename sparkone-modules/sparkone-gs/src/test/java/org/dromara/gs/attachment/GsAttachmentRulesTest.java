package org.dromara.gs.attachment;

import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 附件格式规则：白名单交集、扩展名与类型、文件头识别
 */
@Tag("dev")
@Tag("prod")
class GsAttachmentRulesTest {

    private static byte[] bytes(int... v) {
        byte[] b = new byte[32];
        for (int i = 0; i < v.length; i++) {
            b[i] = (byte) v[i];
        }
        return b;
    }

    private static byte[] ascii(int offset, String s) {
        byte[] b = new byte[32];
        System.arraycopy(s.getBytes(StandardCharsets.US_ASCII), 0, b, offset, s.length());
        return b;
    }

    @Test
    void whitelistIntersectsQuestionSetting() {
        assertEquals(List.of("jpg", "png"), GsAttachmentRules.allowedFormats("image", null));
        assertEquals(List.of("jpg", "png"), GsAttachmentRules.allowedFormats("image", List.of()));
        assertEquals(List.of("png"), GsAttachmentRules.allowedFormats("image", List.of("png", "gif", "webp")));
        assertEquals(List.of("jpg"), GsAttachmentRules.allowedFormats("image", List.of(".JPEG")));
        assertTrue(GsAttachmentRules.allowedFormats("image", List.of("gif", "webp")).isEmpty());
        assertEquals(List.of("mp3", "wav", "aac"), GsAttachmentRules.allowedFormats("audio", null));
        assertTrue(GsAttachmentRules.allowedFormats("audio", List.of("m4a")).isEmpty());
        assertEquals(List.of("mp4"), GsAttachmentRules.allowedFormats("video", null));
        assertEquals(List.of("pdf"), GsAttachmentRules.allowedFormats("document", null));
        assertTrue(GsAttachmentRules.allowedFormats("text", null).isEmpty());
        assertEquals(List.of("jpg", "jpeg", "png"), GsAttachmentRules.acceptList("image", null));
        assertTrue(GsAttachmentRules.acceptList("image", List.of("gif")).isEmpty());
    }

    @Test
    void maxCount() {
        assertEquals(9, GsAttachmentRules.maxCount(null));
        assertEquals(3, GsAttachmentRules.maxCount(3));
        assertEquals(9, GsAttachmentRules.maxCount(0));
    }

    @Test
    void initChecksExtensionContentTypeAndSize() {
        assertEquals("jpg", GsAttachmentRules.validateInit("image", null, "a.JPEG", "image/jpeg", 100L));
        assertEquals("png", GsAttachmentRules.validateInit("image", List.of("png"), "a.b.png", "image/png; x=1", 1L));
        assertThrows(ServiceException.class, () -> GsAttachmentRules.validateInit("image", null, "a.gif", "image/gif", 1L));
        assertThrows(ServiceException.class, () -> GsAttachmentRules.validateInit("image", List.of("png"), "a.jpg", "image/jpeg", 1L));
        assertThrows(ServiceException.class, () -> GsAttachmentRules.validateInit("image", null, "a.jpg", "image/png", 1L));
        assertThrows(ServiceException.class, () -> GsAttachmentRules.validateInit("image", null, "noext", "image/jpeg", 1L));
        assertThrows(ServiceException.class, () -> GsAttachmentRules.validateInit("image", null, "a.jpg", null, 1L));
        assertThrows(ServiceException.class, () -> GsAttachmentRules.validateInit("image", null, "a.jpg", "image/jpeg", 0L));
        assertThrows(ServiceException.class, () -> GsAttachmentRules.validateInit("image", null, "a.jpg", "image/jpeg",
            GsAttachmentRules.MAX_FILE_SIZE + 1));
        assertEquals("mp4", GsAttachmentRules.validateInit("video", null, "v.mp4", "video/mp4", GsAttachmentRules.MAX_FILE_SIZE));
        // 题目设置与白名单交集为空：不允许任何上传
        assertThrows(ServiceException.class, () -> GsAttachmentRules.validateInit("image", List.of("gif"), "a.png", "image/png", 1L));
    }

    @Test
    void imageHeaders() {
        assertTrue(GsAttachmentRules.matchesHeader("jpg", bytes(0xFF, 0xD8, 0xFF, 0xE0)));
        assertFalse(GsAttachmentRules.matchesHeader("jpg", bytes(0x89, 0x50, 0x4E, 0x47)));
        assertTrue(GsAttachmentRules.matchesHeader("png", bytes(0x89, 0x50, 0x4E, 0x47)));
        assertFalse(GsAttachmentRules.matchesHeader("png", bytes(0xFF, 0xD8, 0xFF)));
        assertFalse(GsAttachmentRules.matchesHeader("png", new byte[2]));
    }

    @Test
    void audioHeaders() {
        assertTrue(GsAttachmentRules.matchesHeader("mp3", ascii(0, "ID3")));
        assertTrue(GsAttachmentRules.matchesHeader("mp3", bytes(0xFF, 0xFB, 0x90)));
        assertTrue(GsAttachmentRules.matchesHeader("mp3", bytes(0xFF, 0xE3)));
        // AAC ADTS 的 FFF1 层标志为 00，不能当 MP3
        assertFalse(GsAttachmentRules.matchesHeader("mp3", bytes(0xFF, 0xF1)));
        assertFalse(GsAttachmentRules.matchesHeader("mp3", bytes(0xFF, 0x00)));
        byte[] wav = ascii(0, "RIFF");
        System.arraycopy("WAVE".getBytes(StandardCharsets.US_ASCII), 0, wav, 8, 4);
        assertTrue(GsAttachmentRules.matchesHeader("wav", wav));
        assertFalse(GsAttachmentRules.matchesHeader("wav", ascii(0, "RIFF")));
        assertTrue(GsAttachmentRules.matchesHeader("aac", bytes(0xFF, 0xF1)));
        assertTrue(GsAttachmentRules.matchesHeader("aac", bytes(0xFF, 0xF9)));
        assertTrue(GsAttachmentRules.matchesHeader("aac", ascii(4, "ftyp")));
        assertFalse(GsAttachmentRules.matchesHeader("aac", bytes(0xFF, 0xFB)));
    }

    @Test
    void videoAndPdfHeaders() {
        assertTrue(GsAttachmentRules.matchesHeader("mp4", ascii(4, "ftyp")));
        assertFalse(GsAttachmentRules.matchesHeader("mp4", ascii(0, "ftyp")));
        assertTrue(GsAttachmentRules.matchesHeader("pdf", ascii(0, "%PDF-1.7")));
        assertFalse(GsAttachmentRules.matchesHeader("pdf", ascii(0, "<html>")));
        assertFalse(GsAttachmentRules.matchesHeader("exe", ascii(0, "MZ")));
        assertFalse(GsAttachmentRules.matchesHeader("jpg", null));
    }
}
