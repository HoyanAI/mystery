package org.dromara.gs.report.domain.vo;

import lombok.Data;

import java.time.LocalDate;

/**
 * 有已放行任务的轮次
 *
 * @author jin
 */
@Data
public class GsReportRoundVo {

    private Long roundId;
    private String roundName;
    private LocalDate startDate;
    private LocalDate endDate;
    /** 已放行任务数（客户只算授权门店） */
    private Integer releasedCount;
}
