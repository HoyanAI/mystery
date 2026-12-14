package org.dromara.gs.dispatch.domain.vo;

import java.util.Date;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 准入状态
 *
 * @author jin
 */
@Data
public class GsAdmissionVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 访问员编号 */
    private Long visitorId;

    /** 访问员昵称 */
    private String visitorName;

    /** 认证状态 */
    private String authStatus;

    /** 本轮准入是否通过 */
    private Boolean passed;

    /** 通过时间 */
    private Date passedTime;

    /** 本轮承接的任务数 */
    private Integer taskCount;
}
