package org.dromara.gs.settlement;

import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 补偿校验、批次汇总、批次号
 */
@Tag("dev")
@Tag("prod")
class GsSettlementRulesTest {

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    private static String amountError(String s) {
        return assertThrows(ServiceException.class, () -> GsSettlementRules.checkCompensationAmount(s == null ? null : d(s))).getMessage();
    }

    @Test
    void compensationAmountBoundaries() {
        assertEquals(d("20.00"), GsSettlementRules.checkCompensationAmount(d("20")));
        assertEquals(d("0.01"), GsSettlementRules.checkCompensationAmount(d("0.01")));
        assertEquals(d("10000.00"), GsSettlementRules.checkCompensationAmount(d("10000")));
        assertEquals(d("1.10"), GsSettlementRules.checkCompensationAmount(d("1.100")));
        assertEquals("补偿金额不能为空", amountError(null));
        assertEquals("补偿金额必须大于 0", amountError("0"));
        assertEquals("补偿金额必须大于 0", amountError("-1"));
        assertEquals("补偿金额不能超过 10000", amountError("10000.01"));
        assertEquals("补偿金额最多 2 位小数", amountError("1.001"));
    }

    @Test
    void reasonRequiredAndLimited() {
        assertEquals("补拍", GsSettlementRules.checkReason("  补拍 "));
        assertEquals("补偿原因不能为空", assertThrows(ServiceException.class, () -> GsSettlementRules.checkReason("  ")).getMessage());
        assertEquals("补偿原因不能为空", assertThrows(ServiceException.class, () -> GsSettlementRules.checkReason(null)).getMessage());
        assertEquals(200, GsSettlementRules.checkReason("a".repeat(200)).length());
        assertThrows(ServiceException.class, () -> GsSettlementRules.checkReason("a".repeat(201)));
    }

    @Test
    void undertookByCurrentVisitorOrTaskItem() {
        assertTrue(GsSettlementRules.undertook(1L, 1L, false));
        assertTrue(GsSettlementRules.undertook(1L, null, true));
        assertTrue(GsSettlementRules.undertook(1L, 2L, true));
        assertFalse(GsSettlementRules.undertook(1L, 2L, false));
        assertFalse(GsSettlementRules.undertook(1L, null, false));
        assertFalse(GsSettlementRules.undertook(null, null, true));
    }

    @Test
    void summarizeSameVisitorMultiplePricesAndCompensation() {
        // 同一访问员：一家店 150（调价后）、一家 100，再加补偿 20，合计 270、3 条
        GsSettlementRules.Summary s = GsSettlementRules.summarize(List.of(
            new GsSettlementRules.Line(7L, "task", d("150")),
            new GsSettlementRules.Line(7L, "task", d("100.00")),
            new GsSettlementRules.Line(7L, "compensation", d("20")),
            new GsSettlementRules.Line(3L, "task", d("99.99"))));
        assertEquals(4, s.itemCount());
        assertEquals(2, s.visitorCount());
        assertEquals(d("369.99"), s.totalAmount());
        // 访问员按编号升序
        assertEquals(3L, s.visitors().get(0).visitorId());
        GsSettlementRules.VisitorTotal v = s.visitors().get(1);
        assertEquals(7L, v.visitorId());
        assertEquals(3, v.itemCount());
        assertEquals(d("250.00"), v.taskAmount());
        assertEquals(d("20.00"), v.compensationAmount());
        assertEquals(d("270.00"), v.total());
    }

    @Test
    void summarizeIsExactToTheCent() {
        // 0.1 + 0.2 用 double 会得到 0.30000000000000004
        GsSettlementRules.Summary s = GsSettlementRules.summarize(List.of(
            new GsSettlementRules.Line(1L, "task", d("0.10")), new GsSettlementRules.Line(1L, "task", d("0.20"))));
        assertEquals(d("0.30"), s.totalAmount());
        assertEquals(d("0.30"), s.visitors().get(0).total());
    }

    @Test
    void summarizeEmpty() {
        GsSettlementRules.Summary s = GsSettlementRules.summarize(List.of());
        assertEquals(0, s.itemCount());
        assertEquals(0, s.visitorCount());
        assertEquals(d("0.00"), s.totalAmount());
    }

    @Test
    void batchNoAndNextSeq() {
        LocalDate day = LocalDate.of(2026, 12, 14);
        assertEquals("20261214-001", GsSettlementRules.batchNo(day, 1));
        assertEquals("20261214-1000", GsSettlementRules.batchNo(day, 1000));
        assertEquals(1, GsSettlementRules.nextSeq(null, day));
        assertEquals(1, GsSettlementRules.nextSeq("20261213-009", day));
        assertEquals(2, GsSettlementRules.nextSeq("20261214-001", day));
        assertEquals(10, GsSettlementRules.nextSeq("20261214-009", day));
        assertEquals(1001, GsSettlementRules.nextSeq("20261214-1000", day));
        assertEquals(1, GsSettlementRules.nextSeq("20261214-abc", day));
    }
}
