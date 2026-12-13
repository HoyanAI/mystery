package org.dromara.gs.customer.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 重置客户账号密码入参
 *
 * @author jin
 */
@Data
public class GsCustomerPasswordBo {

    /** 新密码 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在{min}到{max}个字符之间")
    private String password;
}
