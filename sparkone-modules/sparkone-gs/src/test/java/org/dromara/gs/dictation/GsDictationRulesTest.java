package org.dromara.gs.dictation;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("dev")
@Tag("prod")
class GsDictationRulesTest {

    private static QuestionnaireSchema.Question q(String kind, boolean transcribe) {
        QuestionnaireSchema.Question q = new QuestionnaireSchema.Question();
        q.key = "q_a";
        q.kind = kind;
        q.transcribe = transcribe;
        return q;
    }

    private static byte[] bytes(int... v) {
        byte[] b = new byte[32];
        for (int i = 0; i < v.length; i++) {
            b[i] = (byte) v[i];
        }
        return b;
    }

    private static byte[] ascii(int offset, String s) {
        byte[] b = new byte[32];
        byte[] a = s.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(a, 0, b, offset, a.length);
        return b;
    }

    private static final byte[] WEBM = bytes(0x1A, 0x45, 0xDF, 0xA3, 0x01);
    private static final byte[] OGG = ascii(0, "OggS");
    private static final byte[] M4A = ascii(4, "ftypM4A ");
    private static final byte[] MP3_ID3 = ascii(0, "ID3");
    private static final byte[] MP3_FRAME = bytes(0xFF, 0xFB, 0x90);
    private static final byte[] WAV = wav();

    private static byte[] wav() {
        byte[] b = ascii(0, "RIFF");
        byte[] w = "WAVE".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(w, 0, b, 8, 4);
        return b;
    }

    @Test
    void onlyTextQuestionsWithTranscribeAreEligible() {
        assertTrue(GsDictationRules.eligible(q("text", true)));
        assertTrue(GsDictationRules.eligible(q("textarea", true)));
        assertFalse(GsDictationRules.eligible(q("text", false)));
        assertFalse(GsDictationRules.eligible(q("number", true)));
        assertFalse(GsDictationRules.eligible(q("audio", true)));
        assertFalse(GsDictationRules.eligible(null));
    }

    @Test
    void requireEligibleExplainsWhy() {
        assertEquals("题目不存在或不可作答", assertThrows(ServiceException.class, () -> GsDictationRules.requireEligible(null)).getMessage());
        assertEquals("该题不是文本题，不能口述",
            assertThrows(ServiceException.class, () -> GsDictationRules.requireEligible(q("audio", true))).getMessage());
        assertEquals("该题未开启口述转写",
            assertThrows(ServiceException.class, () -> GsDictationRules.requireEligible(q("text", false))).getMessage());
        GsDictationRules.requireEligible(q("textarea", true));
    }

    @Test
    void durationMustBeOneToSixHundred() {
        GsDictationRules.validateDuration(1);
        GsDictationRules.validateDuration(600);
        assertThrows(ServiceException.class, () -> GsDictationRules.validateDuration(0));
        assertThrows(ServiceException.class, () -> GsDictationRules.validateDuration(601));
        assertThrows(ServiceException.class, () -> GsDictationRules.validateDuration(null));
    }

    @Test
    void acceptsEachFormatWithMatchingHeader() {
        assertEquals("webm", GsDictationRules.validateFile("a.webm", null, 10, WEBM));
        assertEquals("ogg", GsDictationRules.validateFile("a.OGG", null, 10, OGG));
        assertEquals("m4a", GsDictationRules.validateFile("a.m4a", null, 10, M4A));
        assertEquals("mp4", GsDictationRules.validateFile("a.mp4", null, 10, M4A));
        assertEquals("mp3", GsDictationRules.validateFile("a.mp3", null, 10, MP3_ID3));
        assertEquals("mp3", GsDictationRules.validateFile("a.mp3", null, 10, MP3_FRAME));
        assertEquals("wav", GsDictationRules.validateFile("a.wav", null, 10, WAV));
    }

    @Test
    void rejectsHeaderMismatchUnknownExtensionAndBadSize() {
        assertThrows(ServiceException.class, () -> GsDictationRules.validateFile("a.webm", null, 10, OGG));
        assertThrows(ServiceException.class, () -> GsDictationRules.validateFile("a.mp3", null, 10, WEBM));
        assertThrows(ServiceException.class, () -> GsDictationRules.validateFile("a.wav", null, 10, MP3_ID3));
        assertThrows(ServiceException.class, () -> GsDictationRules.validateFile("a.exe", null, 10, WEBM));
        assertThrows(ServiceException.class, () -> GsDictationRules.validateFile("a.aac", null, 10, MP3_FRAME));
        assertThrows(ServiceException.class, () -> GsDictationRules.validateFile("a.webm", null, 0, WEBM));
        assertThrows(ServiceException.class,
            () -> GsDictationRules.validateFile("a.webm", null, GsDictationRules.MAX_FILE_SIZE + 1, WEBM));
        GsDictationRules.validateFile("a.webm", null, GsDictationRules.MAX_FILE_SIZE, WEBM);
    }

    @Test
    void fallsBackToContentTypeWhenNoExtension() {
        assertEquals("webm", GsDictationRules.validateFile("blob", "audio/webm;codecs=opus", 10, WEBM));
        assertEquals("m4a", GsDictationRules.validateFile(null, "audio/mp4", 10, M4A));
        assertThrows(ServiceException.class, () -> GsDictationRules.validateFile("blob", "text/plain", 10, WEBM));
    }

    @Test
    void contentTypeFollowsExtension() {
        assertEquals("audio/webm", GsDictationRules.contentTypeOf("webm"));
        assertEquals("audio/mp4", GsDictationRules.contentTypeOf("m4a"));
    }
}
