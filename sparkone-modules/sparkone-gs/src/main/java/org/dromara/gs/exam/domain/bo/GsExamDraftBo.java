package org.dromara.gs.exam.domain.bo;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.dromara.gs.exam.engine.ExamQuestion;

import java.util.List;

/**
 * 保存试卷草稿（整份覆盖）
 *
 * @author jin
 */
@Data
public class GsExamDraftBo {

    /** 试卷名称 */
    @NotBlank(message = "试卷名称不能为空")
    @Size(max = 100, message = "试卷名称不能超过{max}个字")
    private String paperName;

    /** 题目，按顺序 */
    @NotNull(message = "题目不能为空")
    private List<ExamQuestion> questions;

    /** 培训材料编号，按展示顺序 */
    private List<Long> materialIds;

    /** 及格线百分比，100 表示必须全对 */
    @NotNull(message = "及格线不能为空")
    @Min(value = 1, message = "及格线不能小于{value}%")
    @Max(value = 100, message = "及格线不能大于{value}%")
    private Integer passRate;

    /** 最多可考次数，0 表示不限 */
    @NotNull(message = "考试次数不能为空")
    @Min(value = 0, message = "考试次数不能小于{value}")
    @Max(value = 99, message = "考试次数不能大于{value}")
    private Integer maxAttempts;

    /** 是否打乱题目顺序，随版本发布生效 */
    private Boolean shuffle;

    /** 同版本通过后，本项目后续轮次是否免考。只用于项目考试，保存后立即生效 */
    private Boolean reusePassed;
}
