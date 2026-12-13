package org.dromara.gs.questionnaire.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 状态变更入参（项目：0 进行中 1 已归档；问卷、版本：0 启用/可用 1 停用）
 *
 * @author jin
 */
@Data
public class GsStatusBo {

    /** 状态 */
    @NotBlank(message = "状态不能为空")
    @Pattern(regexp = "^[01]$", message = "状态取值不正确")
    private String status;
}
