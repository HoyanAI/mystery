package org.dromara.gs.customer.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 客户账号启用停用入参
 *
 * @author jin
 */
@Data
public class GsCustomerStatusBo {

    /** 状态：0 正常，1 停用 */
    @NotBlank(message = "状态不能为空")
    @Pattern(regexp = "^[01]$", message = "状态取值不正确")
    private String status;
}
