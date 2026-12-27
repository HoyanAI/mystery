package org.dromara.gs.exam.domain.bo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 重置某位访问员的考试次数
 *
 * @author jin
 */
@Data
public class GsExamResetBo {

    /** 访问员编号 */
    @NotNull(message = "访问员不能为空")
    private Long visitorId;

    /** 轮次，项目考试必填 */
    private Long roundId;
}
