package org.dromara.gs.review.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.math.BigDecimal;

/**
 * 结算条目（交叉数据：带租户与访问员）。放行时生成，{@code (tenant_id, task_id)} 唯一
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_settlement_item")
public class GsSettlementItem extends TenantEntity {

    /** 结算条目编号 */
    @TableId(value = "item_id")
    private Long itemId;
    private Long taskId;
    private Long visitorId;
    private Long roundId;
    /** 金额：放行时的最终单价 */
    private BigDecimal amount;
    /** 状态：pending 待结算 */
    private String status;
}
