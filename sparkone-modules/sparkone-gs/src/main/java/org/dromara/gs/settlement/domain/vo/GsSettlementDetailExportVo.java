package org.dromara.gs.settlement.domain.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import cn.idev.excel.annotation.ExcelProperty;
import cn.idev.excel.annotation.format.NumberFormat;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 工资表“明细”工作表的一行
 *
 * @author jin
 */
@Data
@ExcelIgnoreUnannotated
public class GsSettlementDetailExportVo {

    @ExcelProperty("访问员编号")
    private String visitorId;
    @ExcelProperty("实名")
    private String realName;
    @ExcelProperty("门店编码")
    private String storeCode;
    @ExcelProperty("门店名称")
    private String storeName;
    @ExcelProperty("轮次")
    private String roundName;
    @ExcelProperty("类型")
    private String kind;
    @ExcelProperty("金额")
    @NumberFormat("0.00")
    private BigDecimal amount;
    @ExcelProperty("原因")
    private String reason;
    @ExcelProperty("放行时间")
    private String releasedTime;
}
