package org.dromara.gs.report.domain.bo;

import lombok.Data;

/**
 * 报告任务列表查询条件（门店字段取任务上的门店快照）
 *
 * @author jin
 */
@Data
public class GsReportQueryBo {

    /** 轮次 */
    private Long roundId;
    /** 大区（精确） */
    private String region;
    /** 小区（精确） */
    private String subRegion;
    /** 城市（精确） */
    private String city;
    /** 门店编码（模糊） */
    private String storeCode;
}
