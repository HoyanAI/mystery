package org.dromara.gs.report;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 标准报告规则：答案显示文字、合格线、比率、附件权限
 */
@Tag("dev")
@Tag("prod")
class GsReportRulesTest {

    private static QuestionnaireSchema.Question question(String kind) {
        QuestionnaireSchema.Question q = new QuestionnaireSchema.Question();
        q.key = "q_1";
        q.kind = kind;
        q.maxRating = 5;
        q.options.add(new QuestionnaireSchema.Option("热情", "a", BigDecimal.TEN));
        q.options.add(new QuestionnaireSchema.Option("一般", "b", BigDecimal.ZERO));
        q.options.add(new QuestionnaireSchema.Option("冷淡", "1", BigDecimal.ZERO));
        return q;
    }

    @Test
    void singleShowsOptionLabel() {
        assertEquals("热情", GsReportRules.displayText(question("single"), "a"));
        // 数字型选项值：1 与 1.0 同值
        assertEquals("冷淡", GsReportRules.displayText(question("single"), 1));
        assertEquals("冷淡", GsReportRules.displayText(question("single"), 1.0));
        // 未知选项值按原值显示
        assertEquals("zzz", GsReportRules.displayText(question("single"), "zzz"));
    }

    @Test
    void multiJoinsLabels() {
        assertEquals("热情、一般", GsReportRules.displayText(question("multi"), List.of("a", "b")));
        assertEquals("热情", GsReportRules.displayText(question("multi"), List.of("a")));
        assertNull(GsReportRules.displayText(question("multi"), List.of()));
    }

    @Test
    void ratingShowsXOverMax() {
        assertEquals("4/5", GsReportRules.displayText(question("rating"), 4));
        assertEquals("3.5/5", GsReportRules.displayText(question("rating"), 3.5));
        assertEquals("4/5", GsReportRules.displayText(question("rating"), 4.0));
    }

    @Test
    void judgedWrapperShowsScoreOnly() {
        // 只有判定得分、没有作答内容：不显示文字
        assertNull(GsReportRules.displayText(question("text"), Map.of("judged", 8)));
        // 判定包装里带了答案：显示答案文字
        assertEquals("热情", GsReportRules.displayText(question("single"), Map.of("judged", 8, "value", "a")));
    }

    @Test
    void textAndNumberAreShownAsIs() {
        assertEquals("服务很好", GsReportRules.displayText(question("text"), "服务很好"));
        assertEquals("12.5", GsReportRules.displayText(question("number"), 12.50));
        assertEquals("0", GsReportRules.displayText(question("number"), 0));
        assertNull(GsReportRules.displayText(question("text"), ""));
        assertNull(GsReportRules.displayText(question("text"), null));
    }

    @Test
    void attachmentKindsHaveNoText() {
        assertNull(GsReportRules.displayText(question("image"), List.of("x")));
        assertNull(GsReportRules.displayText(question("audio"), "x"));
    }

    @Test
    void passLineFromSnapshot() {
        assertEquals(new BigDecimal("85.00"), GsReportRules.passLineOf("{\"passLine\": 85}"));
        assertEquals(new BigDecimal("72.50"), GsReportRules.passLineOf("{\"passLine\": 72.5}"));
        // 没有快照、没有字段、字段不是数字：默认 80
        assertEquals(new BigDecimal("80"), GsReportRules.passLineOf(null));
        assertEquals(new BigDecimal("80"), GsReportRules.passLineOf("{\"qcSampleRate\": 20}"));
        assertEquals(new BigDecimal("80"), GsReportRules.passLineOf("{\"passLine\": \"x\"}"));
    }

    @Test
    void passedIsNotBelowLine() {
        BigDecimal line = new BigDecimal("80");
        assertTrue(GsReportRules.isPassed(new BigDecimal("80.00"), line));
        assertTrue(GsReportRules.isPassed(new BigDecimal("95"), line));
        assertFalse(GsReportRules.isPassed(new BigDecimal("79.99"), line));
        assertFalse(GsReportRules.isPassed(null, line));
    }

    @Test
    void rateKeepsTwoDecimalsAndNullOnZeroDenominator() {
        assertEquals(new BigDecimal("66.67"), GsReportRules.rate(2, 3));
        assertEquals(new BigDecimal("100.00"), GsReportRules.rate(5, 5));
        assertEquals(new BigDecimal("0.00"), GsReportRules.rate(0, 4));
        assertNull(GsReportRules.rate(0, 0));
        assertNull(GsReportRules.rate(3, 0));
    }

    @Test
    void scaleAverage() {
        assertEquals(new BigDecimal("83.33"), GsReportRules.scale2(new BigDecimal("83.3333333")));
        assertNull(GsReportRules.scale2(null));
    }

    @Test
    void audioDetectedByContentType() {
        assertTrue(GsReportRules.isAudio("audio/mpeg"));
        assertTrue(GsReportRules.isAudio("Audio/WAV"));
        assertFalse(GsReportRules.isAudio("image/png"));
        assertFalse(GsReportRules.isAudio("video/mp4"));
        assertFalse(GsReportRules.isAudio(null));
    }

    @Test
    void customerAudioNeedsAudioSwitch() {
        // 录音开关关：录音取不到，图片只看附件开关
        ServiceException e = assertThrows(ServiceException.class,
            () -> GsReportRules.checkAttachment(false, false, true, "audio/mpeg"));
        assertEquals("没有查看录音的权限", e.getMessage());
        assertDoesNotThrow(() -> GsReportRules.checkAttachment(false, false, true, "image/jpeg"));
        // 录音开关开、附件开关关：录音可以，图片不行
        assertDoesNotThrow(() -> GsReportRules.checkAttachment(false, true, false, "audio/mpeg"));
        ServiceException e2 = assertThrows(ServiceException.class,
            () -> GsReportRules.checkAttachment(false, true, false, "image/jpeg"));
        assertEquals("没有查看附件的权限", e2.getMessage());
        // 视频、文档按附件开关
        assertThrows(ServiceException.class, () -> GsReportRules.checkAttachment(false, true, false, "video/mp4"));
        assertDoesNotThrow(() -> GsReportRules.checkAttachment(false, false, true, "application/pdf"));
    }

    @Test
    void staffIsNeverRestricted() {
        assertDoesNotThrow(() -> GsReportRules.checkAttachment(true, false, false, "audio/mpeg"));
        assertDoesNotThrow(() -> GsReportRules.checkAttachment(true, false, false, "image/png"));
    }
}
