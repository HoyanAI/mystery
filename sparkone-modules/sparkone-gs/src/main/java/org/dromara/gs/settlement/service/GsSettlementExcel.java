package org.dromara.gs.settlement.service;

import cn.idev.excel.ExcelWriter;
import cn.idev.excel.FastExcel;
import cn.idev.excel.write.metadata.WriteSheet;
import cn.idev.excel.write.style.column.LongestMatchColumnWidthStyleStrategy;
import org.dromara.gs.settlement.domain.vo.GsSettlementDetailExportVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementExportData;
import org.dromara.gs.settlement.domain.vo.GsSettlementSummaryExportVo;

import java.io.OutputStream;

/**
 * 工资表 Excel：两个工作表。框架的 ExcelUtil 只写单个工作表，这里直接用 ExcelWriter 写两个
 *
 * @author jin
 */
public final class GsSettlementExcel {

    public static final String SHEET_SUMMARY = "按访问员汇总";
    public static final String SHEET_DETAIL = "明细";

    private GsSettlementExcel() {
    }

    /** 写入输出流，不关闭流 */
    public static void write(GsSettlementExportData data, OutputStream os) {
        try (ExcelWriter writer = FastExcel.write(os).autoCloseStream(false)
            .registerWriteHandler(new LongestMatchColumnWidthStyleStrategy()).build()) {
            WriteSheet summary = FastExcel.writerSheet(0, SHEET_SUMMARY).head(GsSettlementSummaryExportVo.class).build();
            writer.write(data.summary(), summary);
            WriteSheet detail = FastExcel.writerSheet(1, SHEET_DETAIL).head(GsSettlementDetailExportVo.class).build();
            writer.write(data.details(), detail);
        }
    }
}
