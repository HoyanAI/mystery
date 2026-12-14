package org.dromara.gs.report.domain.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 汇总导出行（与页面汇总同一份数据）
 *
 * @author jin
 */
@Data
@ExcelIgnoreUnannotated
public class GsReportSummaryExportVo {

    @ExcelProperty("名称")
    private String label;
    @ExcelProperty("大区")
    private String region;
    @ExcelProperty("门店编码")
    private String storeCode;
    @ExcelProperty("任务数")
    private Long taskCount;
    @ExcelProperty("放行数")
    private Long releasedCount;
    @ExcelProperty("完成率（%）")
    private BigDecimal completionRate;
    @ExcelProperty("平均分")
    private BigDecimal avgTotal;
    @ExcelProperty("合格数")
    private Long passCount;
    @ExcelProperty("通过率（%）")
    private BigDecimal passRate;
}
