package org.dromara.gs.dispatch.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/** 批量派店中一项单店任务的发邀结果。 */
@Data
@AllArgsConstructor
public class GsBatchInviteResultVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 单店任务编号 */
    private Long taskId;

    /** 邀请是否发出 */
    private Boolean success;

    /** 发送结果或失败原因 */
    private String message;
}
