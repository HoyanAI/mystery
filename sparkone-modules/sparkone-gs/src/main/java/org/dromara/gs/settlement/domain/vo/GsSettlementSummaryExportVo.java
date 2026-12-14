package org.dromara.gs.settlement.domain.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import cn.idev.excel.annotation.ExcelProperty;
import cn.idev.excel.annotation.format.NumberFormat;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 工资表“按访问员汇总”工作表的一行。不含身份证号
 *
 * @author jin
 */
@Data
@ExcelIgnoreUnannotated
public class GsSettlementSummaryExportVo {

    @ExcelProperty("访问员编号")
    private String visitorId;
    @ExcelProperty("实名")
    private String realName;
    @ExcelProperty("手机号")
    private String mobile;
    @ExcelProperty("条目数")
    private Integer itemCount;
    @ExcelProperty("任务结算金额")
    @NumberFormat("0.00")
    private BigDecimal taskAmount;
    @ExcelProperty("补偿金额")
    @NumberFormat("0.00")
    private BigDecimal compensationAmount;
    @ExcelProperty("合计")
    @NumberFormat("0.00")
    private BigDecimal total;
}
