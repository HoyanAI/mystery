package org.dromara.gs.settlement.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 访问员端：本人的结算汇总与最近条目
 *
 * @author jin
 */
@Data
public class GsAppSettlementVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 待结算合计 */
    private BigDecimal pendingTotal = BigDecimal.ZERO;
    /** 已出表合计 */
    private BigDecimal exportedTotal = BigDecimal.ZERO;
    /** 最近的条目（最多 500 条，新的在前） */
    private List<Row> items = new ArrayList<>();

    /** 一条结算 */
    @Data
    public static class Row {
        private Long itemId;
        private String brandName;
        private String storeName;
        private String roundName;
        private BigDecimal amount;
        /** task、compensation */
        private String kind;
        /** pending、exported */
        private String status;
        private String reason;
        private Date exportedTime;
        private Date createTime;
    }
}
