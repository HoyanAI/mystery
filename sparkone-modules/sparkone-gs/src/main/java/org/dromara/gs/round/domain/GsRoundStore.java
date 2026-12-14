package org.dromara.gs.round.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.math.BigDecimal;

/**
 * 当轮名单。租户级，同一轮同一门店唯一
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_round_store")
public class GsRoundStore extends TenantEntity {

    /** 主键 */
    @TableId(value = "id")
    private Long id;

    /** 轮次 */
    private Long roundId;

    /** 门店 */
    private Long storeId;

    /** 基准价 */
    private BigDecimal basePrice;
}
