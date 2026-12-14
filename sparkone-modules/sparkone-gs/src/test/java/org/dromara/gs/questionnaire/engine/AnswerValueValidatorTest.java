package org.dromara.gs.questionnaire.engine;

import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 作答值校验：12 种题型的值形状
 */
@Tag("dev")
@Tag("prod")
class AnswerValueValidatorTest {

    private static QuestionnaireSchema.Question q(String gs, String extraJson) {
        String json = "[" + TestSchemas.module("m_1",
            "{\"type\":\"x\",\"field\":\"q_a\",\"title\":\"题\"," + extraJson + "\"gs\":{" + gs + "}}") + "]";
        return QuestionnaireSchemaParser.parse(TestSchemas.json(json)).questions().get(0);
    }

    private static final String OPTIONS = "\"options\":[{\"label\":\"是\",\"value\":\"o1\"},{\"label\":\"数\",\"value\":2}],";

    @Test
    void singleMustBeAnOption() {
        QuestionnaireSchema.Question q = q("\"kind\":\"single\"", OPTIONS);
        assertEquals("o1", AnswerValueValidator.normalize(q, "o1"));
        assertEquals("2", AnswerValueValidator.normalize(q, 2), "数值选项值归一化为字符串");
        assertEquals("2", AnswerValueValidator.normalize(q, 2.0));
        assertNull(AnswerValueValidator.normalize(q, ""));
        assertNull(AnswerValueValidator.normalize(q, null));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(q, "o9"));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(q, List.of("o1")));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(q, true));
    }

    @Test
    void multiMustBeSubsetWithoutDuplicates() {
        QuestionnaireSchema.Question q = q("\"kind\":\"multi\"", OPTIONS);
        assertEquals(List.of("o1", "2"), AnswerValueValidator.normalize(q, List.of("o1", 2)));
        assertNull(AnswerValueValidator.normalize(q, List.of()));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(q, "o1"));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(q, List.of("o1", "o1")));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(q, List.of("o1", "zz")));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(q, List.of(List.of("o1"))));
    }

    @Test
    void textLimitedTo5000() {
        QuestionnaireSchema.Question t = q("\"kind\":\"text\"", "");
        QuestionnaireSchema.Question ta = q("\"kind\":\"textarea\"", "");
        assertEquals("你好", AnswerValueValidator.normalize(t, "你好"));
        assertEquals("a".repeat(5000), AnswerValueValidator.normalize(ta, "a".repeat(5000)));
        assertNull(AnswerValueValidator.normalize(t, "   "));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(ta, "a".repeat(5001)));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(t, "ab\u0000cd"), "jsonb 不接受 \\u0000");
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(t, 5));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(t, List.of("a")));
    }

    @Test
    void numberRangeAndPrecision() {
        QuestionnaireSchema.Question n = q("\"kind\":\"number\",\"min\":0,\"max\":100,\"precision\":1", "");
        assertEquals(new BigDecimal("12.5"), AnswerValueValidator.normalize(n, 12.5));
        assertEquals(new BigDecimal("7"), AnswerValueValidator.normalize(n, "7.0"));
        assertEquals(BigDecimal.ZERO, AnswerValueValidator.normalize(n, 0));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(n, -1));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(n, 100.1));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(n, 1.25));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(n, "abc"));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(n, Map.of()));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(n, Double.NaN));
        QuestionnaireSchema.Question free = q("\"kind\":\"number\"", "");
        assertEquals(new BigDecimal("0.123456"), AnswerValueValidator.normalize(free, 0.123456));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(free, 0.1234567));
    }

    @Test
    void ratingInRange() {
        QuestionnaireSchema.Question r = q("\"kind\":\"rating\",\"maxRating\":5", "");
        assertEquals(new BigDecimal("3"), AnswerValueValidator.normalize(r, 3));
        assertEquals(new BigDecimal("4.5"), AnswerValueValidator.normalize(r, 4.5));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(r, 0));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(r, 6));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(r, 2.555));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(r, "x"));
    }

    @Test
    void dateAndTime() {
        QuestionnaireSchema.Question d = q("\"kind\":\"date\"", "");
        QuestionnaireSchema.Question t = q("\"kind\":\"time\"", "");
        assertEquals("2026-12-14", AnswerValueValidator.normalize(d, "2026-12-14"));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(d, "2026-13-01"));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(d, "2026/12/14"));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(d, 20261214));
        assertEquals("09:30", AnswerValueValidator.normalize(t, "09:30"));
        assertEquals("23:59:59", AnswerValueValidator.normalize(t, "23:59:59"));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(t, "24:00"));
        assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(t, "9:30"));
    }

    @Test
    void attachmentKindsRejectValues() {
        for (String kind : List.of("image", "audio", "video", "document")) {
            QuestionnaireSchema.Question a = q("\"kind\":\"" + kind + "\"", "");
            assertThrows(ServiceException.class, () -> AnswerValueValidator.normalize(a, "x.jpg"));
        }
        assertNull(AnswerValueValidator.normalize(q("\"kind\":\"image\"", ""), null));
    }
}
