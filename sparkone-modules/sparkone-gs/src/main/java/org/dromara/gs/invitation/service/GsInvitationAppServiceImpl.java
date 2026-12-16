package org.dromara.gs.invitation.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.dispatch.service.GsRepeatRule;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.domain.vo.GsInvitationAppVo;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.dromara.system.domain.SysTenant;
import org.dromara.system.mapper.SysTenantMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 访问员端邀请服务实现
 *
 * @author jin
 */
@Service
public class GsInvitationAppServiceImpl implements IGsInvitationAppService {

    private static final int MAX_ROWS = 200;

    private final GsInvitationMapper invitationMapper;
    private final GsTaskMapper taskMapper;
    private final GsRoundMapper roundMapper;
    private final GsVisitorMapper visitorMapper;
    private final SysTenantMapper tenantMapper;
    private final GsAuditLogService auditLogService;
    private final GsRepeatRule repeatRule;
    private final TransactionTemplate tx;

    public GsInvitationAppServiceImpl(GsInvitationMapper invitationMapper, GsTaskMapper taskMapper,
                                      GsRoundMapper roundMapper, GsVisitorMapper visitorMapper,
                                      SysTenantMapper tenantMapper, GsAuditLogService auditLogService,
                                      GsRepeatRule repeatRule, PlatformTransactionManager transactionManager) {
        this.invitationMapper = invitationMapper;
        this.taskMapper = taskMapper;
        this.roundMapper = roundMapper;
        this.visitorMapper = visitorMapper;
        this.tenantMapper = tenantMapper;
        this.auditLogService = auditLogService;
        this.repeatRule = repeatRule;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public List<GsInvitationAppVo> list(String status) {
        Long visitorId = VisitorScope.requireVisitorId();
        List<GsInvitation> invitations = VisitorScope.listOwned(invitationMapper,
            new LambdaQueryWrapper<GsInvitation>()
                .eq(StrUtil.isNotBlank(status), GsInvitation::getStatus, status)
                .orderByDesc(GsInvitation::getInvitationId)
                .last("limit " + MAX_ROWS),
            GsInvitation::getVisitorId);
        if (invitations.isEmpty()) {
            return new ArrayList<>();
        }
        // 任务、轮次、租户都只按“本人邀请里引用到的编号”批量查，不会读到与本人邀请无关的数据
        Set<Long> taskIds = invitations.stream().map(GsInvitation::getTaskId).collect(Collectors.toSet());
        Set<Long> roundIds = invitations.stream().map(GsInvitation::getRoundId).collect(Collectors.toSet());
        Set<String> tenantIds = invitations.stream().map(GsInvitation::getTenantId).collect(Collectors.toSet());
        Map<Long, GsTask> tasks = VisitorScope.crossTenant(() -> taskMapper.selectList(
                new LambdaQueryWrapper<GsTask>().in(GsTask::getTaskId, taskIds)))
            .stream().collect(Collectors.toMap(GsTask::getTaskId, Function.identity()));
        Map<Long, GsRound> rounds = VisitorScope.crossTenant(() -> roundMapper.selectList(
                new LambdaQueryWrapper<GsRound>().in(GsRound::getRoundId, roundIds)))
            .stream().collect(Collectors.toMap(GsRound::getRoundId, Function.identity()));
        Map<String, String> tenantNames = tenantMapper.selectList(new LambdaQueryWrapper<SysTenant>()
                .select(SysTenant::getTenantId, SysTenant::getCompanyName).in(SysTenant::getTenantId, tenantIds))
            .stream().collect(Collectors.toMap(SysTenant::getTenantId,
                t -> t.getCompanyName() == null ? "" : t.getCompanyName(), (a, b) -> a));
        GsVisitor self = visitorMapper.selectById(visitorId);
        String selfName = self == null ? null : (StrUtil.isNotBlank(self.getNickName()) ? self.getNickName() : self.getRealName());

        List<GsInvitationAppVo> rows = new ArrayList<>(invitations.size());
        for (GsInvitation inv : invitations) {
            GsTask task = tasks.get(inv.getTaskId());
            GsRound round = rounds.get(inv.getRoundId());
            GsInvitationAppVo vo = new GsInvitationAppVo();
            vo.setInvitationId(inv.getInvitationId());
            vo.setTaskId(inv.getTaskId());
            vo.setRoundId(inv.getRoundId());
            vo.setVisitorId(inv.getVisitorId());
            vo.setVisitorName(selfName);
            vo.setStatus(inv.getStatus());
            vo.setSentTime(inv.getSentTime());
            vo.setExpireTime(inv.getExpireTime());
            vo.setRespondTime(inv.getRespondTime());
            vo.setTenantName(tenantNames.get(inv.getTenantId()));
            if (task != null) {
                vo.setStoreName(task.getStoreName());
                vo.setStoreAddress(task.getAddress());
                vo.setCity(task.getCity());
                vo.setFinalPrice(task.getFinalPrice());
            }
            if (round != null) {
                vo.setRoundName(round.getRoundName());
                vo.setStartDate(round.getStartDate());
                vo.setEndDate(round.getEndDate());
            }
            rows.add(vo);
        }
        return rows;
    }

    @Override
    public void accept(Long invitationId) {
        respond(invitationId, GsInvitationStatus.ACCEPTED);
    }

    @Override
    public void reject(Long invitationId) {
        respond(invitationId, GsInvitationStatus.REJECTED);
    }

    private void respond(Long invitationId, String target) {
        Long visitorId = VisitorScope.requireVisitorId();
        // 先按本人条件查出邀请（拿到所属租户）；不是本人的邀请与不存在一样处理
        GsInvitation owned = VisitorScope.oneOwned(invitationMapper,
            new LambdaQueryWrapper<GsInvitation>().eq(GsInvitation::getInvitationId, invitationId),
            GsInvitation::getVisitorId);
        if (owned == null) {
            throw new ServiceException("邀请不存在");
        }
        // 写入在邀请所属租户的上下文里完成，不跨租户写
        TenantHelper.dynamic(owned.getTenantId(),
            () -> tx.executeWithoutResult(s -> doRespond(invitationId, visitorId, target)));
    }

    private void doRespond(Long invitationId, Long visitorId, String target) {
        GsInvitation inv = invitationMapper.selectOne(new LambdaQueryWrapper<GsInvitation>()
            .eq(GsInvitation::getInvitationId, invitationId).eq(GsInvitation::getVisitorId, visitorId), false);
        if (inv == null) {
            throw new ServiceException("邀请不存在");
        }
        if (!GsInvitationStatus.SENT.equals(inv.getStatus())) {
            throw new ServiceException("邀请已处理或已失效");
        }
        Date now = new Date();
        if (inv.getExpireTime() != null && !inv.getExpireTime().after(now)) {
            throw new ServiceException("邀请已过期");
        }
        GsInvitationStateMachine.transit(inv.getStatus(), target);
        boolean accepting = GsInvitationStatus.ACCEPTED.equals(target);
        GsTask task = null;
        if (accepting) {
            GsVisitor self = visitorMapper.selectById(visitorId);
            if (self == null || !GsVisitorConstants.STATUS_NORMAL.equals(self.getStatus())) {
                throw new ServiceException("账号已停用或被拉黑，不能接受邀请");
            }
            task = taskMapper.selectById(inv.getTaskId());
            if (task == null) {
                throw new ServiceException("任务已被分配或已取消，邀请已失效");
            }
            repeatRule.lockAssignment(inv.getTenantId(), task, visitorId);
        }
        // 锁任务行并确认仍是待分配（与前台确认承接人、取消、撤回串行）
        int locked = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, inv.getTaskId())
            .eq(GsTask::getStatus, GsTaskStatus.UNASSIGNED)
            .setSql("status = status"));
        if (locked == 0) {
            throw new ServiceException("任务已被分配或已取消，邀请已失效");
        }
        now = new Date();
        if (inv.getExpireTime() != null && !inv.getExpireTime().after(now)) {
            throw new ServiceException("邀请已过期");
        }
        if (accepting) {
            repeatRule.requireEligible(task, roundMapper.selectById(task.getRoundId()), visitorId, now);
        }
        int rows = invitationMapper.update(null, new LambdaUpdateWrapper<GsInvitation>()
            .eq(GsInvitation::getInvitationId, invitationId)
            .eq(GsInvitation::getVisitorId, visitorId)
            .eq(GsInvitation::getStatus, GsInvitationStatus.SENT)
            .gt(GsInvitation::getExpireTime, now)
            .set(GsInvitation::getStatus, target)
            .set(GsInvitation::getRespondTime, now));
        if (rows == 0) {
            throw new ServiceException("邀请已处理或已失效");
        }
        auditLogService.record(GsAuditLogService.BIZ_INVITATION, invitationId, target,
            Map.of("status", GsInvitationStatus.SENT), Map.of("status", target), null);
    }
}
