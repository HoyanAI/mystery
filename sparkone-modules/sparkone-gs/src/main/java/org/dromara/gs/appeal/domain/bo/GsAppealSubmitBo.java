package org.dromara.gs.appeal.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 发起申诉
 *
 * @author jin
 */
@Data
public class GsAppealSubmitBo {

    @NotNull(message = "任务编号不能为空")
    private Long taskId;

    @NotBlank(message = "申诉内容不能为空")
    @Size(max = 2000, message = "申诉内容不能超过 2000 个字符")
    private String content;
}
