package org.dromara.gs.invitation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 邀请状态变更的唯一入口：状态机检查、带当前状态的条件更新、写审计日志。
 * 不做租户守卫，调用方负责先进入正确的租户上下文，并在事务里调用。
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsInvitationService {

    private final GsInvitationMapper invitationMapper;
    private final GsAuditLogService auditLogService;

    /**
     * 单条条件转移：当前状态必须仍是 from，否则返回 false（已被别处改变）。
     * 不检查状态机以外的前置条件，调用方自行判断
     */
    public boolean transit(GsInvitation inv, String target, String reason) {
        GsInvitationStateMachine.transit(inv.getStatus(), target);
        int rows = invitationMapper.update(null, new LambdaUpdateWrapper<GsInvitation>()
            .eq(GsInvitation::getInvitationId, inv.getInvitationId())
            .eq(GsInvitation::getStatus, inv.getStatus())
            .set(GsInvitation::getStatus, target));
        if (rows == 0) {
            return false;
        }
        auditLogService.record(GsAuditLogService.BIZ_INVITATION, inv.getInvitationId(), target,
            Map.of("status", inv.getStatus()), Map.of("status", target), reason);
        return true;
    }

    /**
     * 撤销任务上的有效邀请（已发出、已接受、已选中），可限定只撤某个访问员的。返回实际撤销的邀请
     */
    public List<GsInvitation> revokeActiveOfTask(Long taskId, Long onlyVisitorId, String reason) {
        List<GsInvitation> active = invitationMapper.selectList(new LambdaQueryWrapper<GsInvitation>()
            .eq(GsInvitation::getTaskId, taskId)
            .eq(onlyVisitorId != null, GsInvitation::getVisitorId, onlyVisitorId)
            .in(GsInvitation::getStatus, GsInvitationStatus.ACTIVE));
        List<GsInvitation> revoked = new ArrayList<>();
        for (GsInvitation inv : active) {
            if (transit(inv, GsInvitationStatus.REVOKED, reason)) {
                revoked.add(inv);
            }
        }
        return revoked;
    }

    /**
     * 按编号撤销还没确定承接人的邀请（已发出、已接受），状态已变化的跳过。返回实际撤销数
     */
    public int revokeOpenByIds(Collection<Long> invitationIds, String reason) {
        if (invitationIds == null || invitationIds.isEmpty()) {
            return 0;
        }
        List<GsInvitation> found = invitationMapper.selectList(new LambdaQueryWrapper<GsInvitation>()
            .in(GsInvitation::getInvitationId, invitationIds)
            .in(GsInvitation::getStatus, GsInvitationStatus.OPEN));
        int n = 0;
        for (GsInvitation inv : found) {
            if (transit(inv, GsInvitationStatus.REVOKED, reason)) {
                n++;
            }
        }
        return n;
    }

    /**
     * 读取邀请，不存在报错
     */
    public GsInvitation require(Long invitationId) {
        GsInvitation inv = invitationId == null ? null : invitationMapper.selectById(invitationId);
        if (inv == null) {
            throw new ServiceException("邀请不存在");
        }
        return inv;
    }
}
