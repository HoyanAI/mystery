package org.dromara.gs.settlement.domain.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 批次详情：批次字段加按访问员汇总的列表（手机号已打码）
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GsSettlementBatchDetailVo extends GsSettlementBatchVo {

    @Serial
    private static final long serialVersionUID = 1L;

    private List<VisitorRow> visitors = new ArrayList<>();

    /** 某访问员在该批次的汇总 */
    @Data
    public static class VisitorRow {
        private Long visitorId;
        private String visitorName;
        private String mobile;
        private Integer itemCount;
        private BigDecimal taskAmount;
        private BigDecimal compensationAmount;
        private BigDecimal total;
    }
}
