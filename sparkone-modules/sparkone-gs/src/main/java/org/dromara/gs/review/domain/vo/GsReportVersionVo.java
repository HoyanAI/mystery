package org.dromara.gs.review.domain.vo;

import lombok.Data;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 报告版本
 *
 * @author jin
 */
@Data
public class GsReportVersionVo {

    private Long reportId;
    private Integer versionNo;
    private String source;
    private BigDecimal total;
    private JsonNode moduleScores;
    private Date createTime;
}
