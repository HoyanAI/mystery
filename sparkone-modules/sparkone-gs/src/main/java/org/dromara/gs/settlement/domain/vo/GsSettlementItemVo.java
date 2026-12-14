package org.dromara.gs.settlement.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 结算条目（员工端）。手机号已打码
 *
 * @author jin
 */
@Data
public class GsSettlementItemVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long itemId;
    private Long taskId;
    private Long visitorId;
    /** 访问员实名 */
    private String visitorName;
    /** 打码手机号 */
    private String mobile;
    private String storeCode;
    private String storeName;
    private Long roundId;
    private String roundName;
    private BigDecimal amount;
    /** task、compensation */
    private String kind;
    /** pending、exported */
    private String status;
    private Long batchId;
    private String batchNo;
    private Date exportedTime;
    private String reason;
    private Date createTime;
}
