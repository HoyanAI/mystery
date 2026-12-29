package org.dromara.gs.questionnaire.domain.bo;

import io.github.linpeilie.annotations.AutoMapper;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.mybatis.core.domain.BaseEntity;
import org.dromara.gs.questionnaire.domain.GsProject;

/**
 * 项目入参与查询条件
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@AutoMapper(target = GsProject.class, reverseConvertGenerate = false)
public class GsProjectBo extends BaseEntity {

    /** 项目编号 */
    private Long projectId;

    /** 项目名称 */
    @NotBlank(message = "项目名称不能为空")
    @Size(max = 100, message = "项目名称长度不能超过{max}个字符")
    private String projectName;

    /** 合同信息 */
    @Size(max = 500, message = "合同信息长度不能超过{max}个字符")
    private String contractInfo;

    /** 状态：0 进行中，1 已归档（仅查询用，新增修改忽略） */
    @Pattern(regexp = "^[01]$", message = "状态取值不正确")
    private String status;

    /** 分页时是否附带轮次及任务进度，默认不统计。 */
    private boolean includeProgress;

    /** 备注 */
    @Size(max = 500, message = "备注长度不能超过{max}个字符")
    private String remark;
}
