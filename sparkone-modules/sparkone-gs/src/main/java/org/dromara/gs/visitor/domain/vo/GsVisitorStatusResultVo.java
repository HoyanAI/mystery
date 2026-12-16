package org.dromara.gs.visitor.domain.vo;

/** 账号状态操作结果。停用确认和确认后收回结果分别由服务端返回。 */
public record GsVisitorStatusResultVo(
    boolean confirmationRequired,
    long returnedTaskCount,
    long remainingTaskCount,
    long remainingInvitationCount,
    boolean cleanupCheckFailed
) {
}
