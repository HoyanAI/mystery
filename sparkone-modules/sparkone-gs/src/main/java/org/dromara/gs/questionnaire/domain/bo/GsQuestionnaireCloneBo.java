package org.dromara.gs.questionnaire.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 克隆问卷入参
 *
 * @author jin
 */
@Data
public class GsQuestionnaireCloneBo {

    /** 目标项目 */
    @NotNull(message = "项目不能为空")
    private Long projectId;

    /** 新问卷名称 */
    @NotBlank(message = "问卷名称不能为空")
    @Size(max = 100, message = "问卷名称长度不能超过{max}个字符")
    private String questionnaireName;
}
