package org.dromara.gs.dispatch.domain.bo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 候选人查询条件
 *
 * @author jin
 */
@Data
public class GsCandidateBo {

    /** 任务编号 */
    @NotNull(message = "任务编号不能为空")
    private Long taskId;

    /** 城市 */
    private String city;

    /** 关键字：昵称、手机号、姓名 */
    private String keyword;

    /** 认证状态 */
    private String authStatus;
}
