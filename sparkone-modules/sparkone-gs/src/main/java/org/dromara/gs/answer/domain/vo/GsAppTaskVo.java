package org.dromara.gs.answer.domain.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 访问员端：任务列表与详情
 *
 * @author jin
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class GsAppTaskVo {
    private Long taskId;
    private String tenantName;
    /** 用于找到本轮考试，已放行的任务不返回 */
    private Long roundId;
    private String roundName;
    private String storeName;
    private String storeCode;
    private String city;
    private String address;
    private BigDecimal finalPrice;
    private LocalDate startDate;
    private LocalDate endDate;
    /** 任务状态原值 */
    private String status;
    /** ready、doing、returned、submitted（评分中、待 QC、已放行合并）；详情另可能为 gated、cancelled */
    private String visitorStatus;
    private String returnReason;
    private Integer submitCount;
}
