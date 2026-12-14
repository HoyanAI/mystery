package org.dromara.gs.settlement.domain.bo;

import lombok.Data;

/**
 * 结算条目查询条件
 *
 * @author jin
 */
@Data
public class GsSettlementQueryBo {

    private Long roundId;
    private Long visitorId;
    /** pending、exported */
    private String status;
    /** task、compensation */
    private String kind;
}
