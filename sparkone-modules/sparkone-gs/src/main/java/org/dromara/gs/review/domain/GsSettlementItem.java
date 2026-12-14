package org.dromara.gs.review.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 结算条目（交叉数据：带租户与访问员）。放行时生成任务结算条目（{@code kind = task} 时 {@code (tenant_id, task_id)} 唯一），也可手工加补偿条目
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
    /** 状态：pending 待结算、exported 已出表 */
    private String status;
    /** 类型：task 任务结算、compensation 手工补偿 */
    private String kind;
    /** 工资表批次 */
    private Long batchId;
    /** 出表时间 */
    private Date exportedTime;
    /** 补偿原因 */
    private String reason;
}
