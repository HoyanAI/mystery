package org.dromara.gs.exam.domain.bo;

import lombok.Data;

/**
 * 考试记录查询条件（后台）
 *
 * @author jin
 */
@Data
public class GsExamAttemptQueryBo {

    /** 轮次，仅项目考试 */
    private Long roundId;

    /** 访问员昵称（模糊）、手机号或姓名（精确） */
    private String keyword;

    /** 是否通过 */
    private Boolean passed;
}
