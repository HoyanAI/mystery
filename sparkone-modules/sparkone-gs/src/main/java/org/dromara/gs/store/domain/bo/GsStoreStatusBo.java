package org.dromara.gs.store.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 门店启用停用入参
 *
 * @author jin
 */
@Data
public class GsStoreStatusBo {

    /** 状态：0 启用，1 停用 */
    @NotBlank(message = "状态不能为空")
    @Pattern(regexp = "^[01]$", message = "状态取值不正确")
    private String status;
}
