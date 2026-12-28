package org.dromara.gs.dispatch.domain.vo;

import java.util.Date;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 邀请（后台）
 *
 * @author jin
 */
@Data
public class GsInvitationVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 邀请编号 */
    private Long invitationId;

    /** 任务编号 */
    private Long taskId;

    /** 轮次编号 */
    private Long roundId;

    /** 访问员编号 */
    private Long visitorId;

    /** 访问员昵称 */
    private String visitorName;

    /** 状态 */
    private String status;

    /** 仍未选定时的承接限制，保留访问员原始响应状态 */
    private String blockedReason;

    /** 发送时间 */
    private Date sentTime;

    /** 过期时间 */
    private Date expireTime;

    /** 响应时间 */
    private Date respondTime;

    /** 本轮考试情况：todo、doing、reusable、failed、exhausted、passed；本轮没有配置考试时为空 */
    private String examStatus;

    /** 本轮已交卷次数 */
    private Integer examAttempts;
}
