package org.dromara.gs.round.importer;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.store.domain.GsStore;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 名单导入的逐行校验，不连库
 */
@Tag("dev")
@Tag("prod")
class GsRoundStoreImportListenerTest {

    private static GsRoundStoreImportListener listener(String... enabledCodes) {
        Map<String, GsStore> stores = new HashMap<>();
        long id = 1;
        for (String c : enabledCodes) {
            GsStore s = new GsStore();
            s.setStoreId(id++);
            s.setStoreCode(c);
            stores.put(c, s);
        }
        return new GsRoundStoreImportListener(codes -> stores);
    }

    private static GsRoundStoreImportVo row(String code, String price) {
        GsRoundStoreImportVo vo = new GsRoundStoreImportVo();
        vo.setStoreCode(code);
        vo.setBasePrice(price);
        return vo;
    }

    @Test
    void validRowsAreCollected() {
        GsRoundStoreImportListener l = listener("A001", "A002");
        l.invoke(row("A001", "100"), null);
        l.invoke(row(" A002 ", "99.5"), null);
        l.doAfterAllAnalysed(null);
        assertTrue(l.getErrors().isEmpty(), l.getErrors().toString());
        assertEquals(2, l.getRows().size());
        assertEquals(new BigDecimal("99.50"), l.getRows().get(1).basePrice());
        assertEquals("A002", l.getRows().get(1).storeCode());
    }

    @Test
    void unmatchedDuplicateAndBadPriceAreAllListed() {
        GsRoundStoreImportListener l = listener("A001");
        l.invoke(row("A001", "10"), null);
        l.invoke(row("A001", "10"), null);
        l.invoke(row("ZZZ", "10"), null);
        l.invoke(row("", "10"), null);
        l.invoke(row("A001x", "abc"), null);
        l.doAfterAllAnalysed(null);
        String all = l.getErrors().stream().map(e -> e.storeCode() + ":" + e.message()).collect(java.util.stream.Collectors.joining("\n"));
        assertTrue(all.contains("在文件内重复"), all);
        assertTrue(all.contains("ZZZ:匹配不上"), all);
        assertTrue(all.contains("门店编码不能为空"), all);
        assertTrue(all.contains("基准价不合法"), all);
        assertEquals(1, l.getRows().size());
        assertEquals(5, l.totalRows());
    }

    @Test
    void unmatchedAndBadPriceOnSameRowReportBoth() {
        GsRoundStoreImportListener l = listener();
        l.invoke(row("Q1", "-1"), null);
        l.doAfterAllAnalysed(null);
        assertEquals(2, l.getErrors().size());
    }

    @Test
    void priceBoundaries() {
        assertEquals(new BigDecimal("0.00"), GsRoundStoreImportListener.parsePrice("0"));
        assertEquals(new BigDecimal("1000000.00"), GsRoundStoreImportListener.parsePrice("1000000"));
        assertEquals(new BigDecimal("1.20"), GsRoundStoreImportListener.parsePrice("1.2"));
        assertEquals(new BigDecimal("1.50"), GsRoundStoreImportListener.parsePrice("1.500"));
        assertNull(GsRoundStoreImportListener.parsePrice("1000000.01"));
        assertNull(GsRoundStoreImportListener.parsePrice("-0.01"));
        assertNull(GsRoundStoreImportListener.parsePrice("1.234"));
        assertNull(GsRoundStoreImportListener.parsePrice(""));
        assertNull(GsRoundStoreImportListener.parsePrice(null));
        assertNull(GsRoundStoreImportListener.parsePrice("12元"));
        assertNotNull(GsRoundStoreImportListener.parsePrice("  5 "));
    }

    @Test
    void rowLimitEnforced() {
        GsRoundStoreImportListener l = listener();
        for (int i = 0; i < GsRoundStoreImportListener.MAX_ROWS; i++) {
            l.invoke(row("C" + i, "1"), null);
        }
        ServiceException e = assertThrows(ServiceException.class, () -> l.invoke(row("X", "1"), null));
        assertTrue(e.getMessage().contains("5000"));
    }
}
