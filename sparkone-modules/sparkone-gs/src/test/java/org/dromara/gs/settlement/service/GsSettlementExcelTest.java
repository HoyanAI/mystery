package org.dromara.gs.settlement.service;

import cn.idev.excel.FastExcel;
import org.dromara.gs.settlement.domain.vo.GsSettlementDetailExportVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementExportData;
import org.dromara.gs.settlement.domain.vo.GsSettlementSummaryExportVo;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 工资表 Excel 写出两个工作表，两次写出内容一致
 */
@Tag("dev")
@Tag("prod")
class GsSettlementExcelTest {

    private static GsSettlementExportData data() {
        GsSettlementSummaryExportVo s = new GsSettlementSummaryExportVo();
        s.setVisitorId("7");
        s.setRealName("张三");
        s.setMobile("13800001111");
        s.setItemCount(3);
        s.setTaskAmount(new BigDecimal("250.00"));
        s.setCompensationAmount(new BigDecimal("20.00"));
        s.setTotal(new BigDecimal("270.00"));
        GsSettlementDetailExportVo d = new GsSettlementDetailExportVo();
        d.setVisitorId("7");
        d.setRealName("张三");
        d.setStoreCode("S001");
        d.setStoreName("一店");
        d.setRoundName("第一轮");
        d.setKind("任务结算");
        d.setAmount(new BigDecimal("150.00"));
        d.setReleasedTime("2026-12-14 10:00:00");
        return new GsSettlementExportData("20261214-001", List.of(s), List.of(d, d));
    }

    private static byte[] write() {
        ByteArrayOutputStream os = new ByteArrayOutputStream();
        GsSettlementExcel.write(data(), os);
        return os.toByteArray();
    }

    @Test
    void writesTwoSheets() {
        byte[] bytes = write();
        List<GsSettlementSummaryExportVo> summary = FastExcel.read(new ByteArrayInputStream(bytes))
            .head(GsSettlementSummaryExportVo.class).sheet(GsSettlementExcel.SHEET_SUMMARY).doReadSync();
        assertEquals(1, summary.size());
        assertEquals("张三", summary.get(0).getRealName());
        assertEquals("13800001111", summary.get(0).getMobile());
        assertEquals(0, new BigDecimal("270.00").compareTo(summary.get(0).getTotal()));
        List<GsSettlementDetailExportVo> detail = FastExcel.read(new ByteArrayInputStream(bytes))
            .head(GsSettlementDetailExportVo.class).sheet(GsSettlementExcel.SHEET_DETAIL).doReadSync();
        assertEquals(2, detail.size());
        assertEquals("S001", detail.get(0).getStoreCode());
        assertEquals("2026-12-14 10:00:00", detail.get(0).getReleasedTime());
    }

    @Test
    void sameDataGivesSameSheetContent() {
        // 工作簿里可能带时间戳，这里比较读回的内容
        List<GsSettlementSummaryExportVo> a = FastExcel.read(new ByteArrayInputStream(write()))
            .head(GsSettlementSummaryExportVo.class).sheet(0).doReadSync();
        List<GsSettlementSummaryExportVo> b = FastExcel.read(new ByteArrayInputStream(write()))
            .head(GsSettlementSummaryExportVo.class).sheet(0).doReadSync();
        assertEquals(a, b);
        assertArrayEquals(new String[]{GsSettlementExcel.SHEET_SUMMARY, GsSettlementExcel.SHEET_DETAIL},
            new String[]{"按访问员汇总", "明细"});
    }
}
