package org.dromara.gs.customer.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.List;

/**
 * 客户账号批量门店授权入参
 *
 * @author jin
 */
@Data
public class GsCustomerAuthBo {

    /** 客户账号的用户编号 */
    @NotEmpty(message = "请选择客户账号")
    private List<Long> userIds;

    /** 门店编号；replace 模式允许为空，表示清空授权 */
    @NotNull(message = "门店不能为空")
    private List<Long> storeIds;

    /** 模式：add 追加，remove 移除，replace 覆盖 */
    @NotBlank(message = "授权模式不能为空")
    @Pattern(regexp = "^(add|remove|replace)$", message = "授权模式取值不正确")
    private String mode;
}
