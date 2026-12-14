package org.dromara.gs.settlement.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.math.BigDecimal;

/**
 * 工资表批次。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_settlement_batch")
public class GsSettlementBatch extends TenantEntity {

    /** 批次编号 */
    @TableId(value = "batch_id")
    private Long batchId;
    /** 批次号：yyyyMMdd-序号 */
    private String batchNo;
    /** 轮次（按轮次生成时有值） */
    private Long roundId;
    private Integer itemCount;
    private Integer visitorCount;
    private BigDecimal totalAmount;
    private String remark;
}
