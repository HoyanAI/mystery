package org.dromara.gs.settlement.domain.vo;

import lombok.Data;
import org.dromara.common.translation.annotation.Translation;
import org.dromara.common.translation.constant.TransConstant;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 工资表批次
 *
 * @author jin
 */
@Data
public class GsSettlementBatchVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long batchId;
    private String batchNo;
    private Long roundId;
    private String roundName;
    private Integer itemCount;
    private Integer visitorCount;
    private BigDecimal totalAmount;
    private String remark;
    private Long createBy;
    /** 创建人姓名 */
    @Translation(type = TransConstant.USER_ID_TO_NAME, mapper = "createBy")
    private String createByName;
    private Date createTime;
}
