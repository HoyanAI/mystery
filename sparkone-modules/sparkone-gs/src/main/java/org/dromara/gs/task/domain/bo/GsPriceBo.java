package org.dromara.gs.task.domain.bo;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 调价入参
 *
 * @author jin
 */
@Data
public class GsPriceBo {

    /** 新的最终单价，0 到 1000000，最多 2 位小数 */
    @NotNull(message = "新单价不能为空")
    @DecimalMin(value = "0", message = "新单价范围 0 到 1000000")
    @DecimalMax(value = "1000000", message = "新单价范围 0 到 1000000")
    @Digits(integer = 7, fraction = 2, message = "新单价最多 2 位小数")
    private BigDecimal newPrice;

    /** 调价原因 */
    @NotBlank(message = "调价原因不能为空")
    @Size(max = 500, message = "调价原因长度不能超过{max}个字符")
    private String reason;
}
