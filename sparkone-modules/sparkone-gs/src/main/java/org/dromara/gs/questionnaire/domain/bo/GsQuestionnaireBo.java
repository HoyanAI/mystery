package org.dromara.gs.questionnaire.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import tools.jackson.databind.JsonNode;

/**
 * 问卷入参与查询条件。新增时 projectId、questionnaireName、scoreMode 必填，schema 可选；
 * 修改时只改名称与计分模式；列表查询用 projectId、questionnaireName、status
 *
 * @author jin
 */
@Data
public class GsQuestionnaireBo {

    /** 问卷编号（修改用） */
    private Long questionnaireId;

    /** 所属项目 */
    private Long projectId;

    /** 问卷名称 */
    @Size(max = 100, message = "问卷名称长度不能超过{max}个字符")
    private String questionnaireName;

    /** 计分模式 */
    @Pattern(regexp = "^(pass_rate|weighted)$", message = "计分模式取值不正确")
    private String scoreMode;

    /** 列表状态为 draft、published、disabled，仍支持按整卷开关 0/1 查询 */
    @Pattern(regexp = "^(draft|published|disabled|[01])$", message = "状态取值不正确")
    private String status;

    /** 初始结构（规则数组，新增时可选） */
    private JsonNode schema;
}
