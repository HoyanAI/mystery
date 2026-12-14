package org.dromara.gs.settlement.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 待结算条目汇总（生成工资表前确认用）
 *
 * @author jin
 */
@Data
public class GsSettlementPendingVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Integer itemCount;
    private Integer visitorCount;
    private BigDecimal totalAmount;
}
