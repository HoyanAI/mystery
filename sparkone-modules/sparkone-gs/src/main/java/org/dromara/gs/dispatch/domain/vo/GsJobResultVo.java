package org.dromara.gs.dispatch.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 手工触发定时任务的结果
 *
 * @author jin
 */
@Data
public class GsJobResultVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 转为已过期的邀请数 */
    private Integer expired;

    /** 发出的提醒数 */
    private Integer reminded;
}
