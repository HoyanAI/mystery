package org.dromara.gs.dispatch.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 发送邀请的单个结果
 *
 * @author jin
 */
@Data
public class GsInviteResultVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 访问员编号 */
    private Long visitorId;

    /** 是否成功 */
    private Boolean success;

    /** 说明 */
    private String message;
}
