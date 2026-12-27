package org.dromara.gs.exam.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新建项目试卷
 *
 * @author jin
 */
@Data
public class GsExamPaperBo {

    /** 项目编号 */
    @NotNull(message = "项目不能为空")
    private Long projectId;

    /** 试卷名称 */
    @NotBlank(message = "试卷名称不能为空")
    @Size(max = 100, message = "试卷名称不能超过{max}个字")
    private String paperName;
}
