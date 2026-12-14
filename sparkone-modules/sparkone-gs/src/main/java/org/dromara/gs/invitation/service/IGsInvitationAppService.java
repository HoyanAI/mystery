package org.dromara.gs.invitation.service;

import org.dromara.gs.invitation.domain.vo.GsInvitationAppVo;

import java.util.List;

/**
 * 访问员端邀请服务。访问员不属于任何租户：查询走 VisitorScope（只查本人），
 * 写入先查出邀请所属租户，再切到该租户上下文里条件更新
 *
 * @author jin
 */
public interface IGsInvitationAppService {

    /** 本人在所有租户的邀请，可按状态筛选 */
    List<GsInvitationAppVo> list(String status);

    /** 接受邀请 */
    void accept(Long invitationId);

    /** 拒绝邀请 */
    void reject(Long invitationId);
}
