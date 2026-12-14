package org.dromara.gs.round.domain.bo;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 手工加入名单的一行
 *
 * @author jin
 */
@Data
public class GsRoundStoreItemBo {

    /** 门店编号 */
    @NotNull(message = "门店不能为空")
    private Long storeId;

    /** 基准价，0 到 1000000，最多 2 位小数 */
    @NotNull(message = "基准价不能为空")
    @DecimalMin(value = "0", message = "基准价范围 0 到 1000000")
    @DecimalMax(value = "1000000", message = "基准价范围 0 到 1000000")
    @Digits(integer = 7, fraction = 2, message = "基准价最多 2 位小数")
    private BigDecimal basePrice;
}
