package org.dromara.gs.report.domain.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 报告任务列表行（已放行任务）
 *
 * @author jin
 */
@Data
public class GsReportTaskVo {

    private Long taskId;
    private Long roundId;
    private String roundName;
    private Long storeId;
    private String storeCode;
    private String storeName;
    private String province;
    private String city;
    private String region;
    private String subRegion;
    /** 最新报告版本号 */
    private Integer versionNo;
    /** 最新报告版本总分 */
    private BigDecimal total;
    /** 合格线（取轮次快照） */
    private BigDecimal passLine;
    private Boolean passed;
    private Date releasedTime;
    /** 已发布的上传报告数 */
    private Integer publishedFileCount;
}
