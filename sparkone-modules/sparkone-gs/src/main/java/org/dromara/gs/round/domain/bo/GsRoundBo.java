package org.dromara.gs.round.domain.bo;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 轮次入参与查询条件（列表查询用 projectId、roundName、status）
 *
 * @author jin
 */
@Data
public class GsRoundBo {

    /** 轮次编号（修改时必填） */
    private Long roundId;

    /** 项目 */
    @NotNull(message = "项目不能为空")
    private Long projectId;

    /** 轮次名称 */
    @NotBlank(message = "轮次名称不能为空")
    @Size(max = 100, message = "轮次名称长度不能超过{max}个字符")
    private String roundName;

    /** 问卷版本 */
    @NotNull(message = "问卷版本不能为空")
    private Long versionId;

    /** 开始日期 */
    @NotNull(message = "开始日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;

    /** 结束日期 */
    @NotNull(message = "结束日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;

    /** 是否要求准入 */
    private Boolean admissionRequired;

    /** 本轮考试的试卷版本，可空。不要求准入时忽略 */
    private Long examVersionId;

    /** 状态（仅查询用） */
    private String status;
}
