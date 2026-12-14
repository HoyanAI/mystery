package org.dromara.gs.task.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 调价记录。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_price_adjust")
public class GsPriceAdjust extends TenantEntity {

    /** 调价编号 */
    @TableId(value = "adjust_id")
    private Long adjustId;
    private Long taskId;
    /** 调整前最终单价 */
    private BigDecimal oldPrice;
    /** 调整后单价 */
    private BigDecimal newPrice;
    /** 相对基准价上调百分比，基准价为 0 时为空 */
    private BigDecimal ratio;
    private String reason;
    /** approved、pending、rejected */
    private String status;
    private Long applicant;
    private Long approver;
    private Date approveTime;
    private String approveRemark;
}
