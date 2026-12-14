package org.dromara.gs.report.domain.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 单店明细导出行（与页面列表同一份数据，加上各模块分）
 *
 * @author jin
 */
@Data
@ExcelIgnoreUnannotated
public class GsReportTaskExportVo {

    @ExcelProperty("门店编码")
    private String storeCode;
    @ExcelProperty("门店名称")
    private String storeName;
    @ExcelProperty("省份")
    private String province;
    @ExcelProperty("城市")
    private String city;
    @ExcelProperty("大区")
    private String region;
    @ExcelProperty("小区")
    private String subRegion;
    @ExcelProperty("总分")
    private BigDecimal total;
    @ExcelProperty("是否合格")
    private String passed;
    @ExcelProperty("放行时间")
    private Date releasedTime;
    /** 各模块分，形如“迎宾：90；收银：80” */
    @ExcelProperty("模块分")
    private String moduleScores;
}
