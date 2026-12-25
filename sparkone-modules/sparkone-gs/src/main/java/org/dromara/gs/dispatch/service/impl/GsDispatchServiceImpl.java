package org.dromara.gs.dispatch.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.DesensitizedUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.answer.GsSheetStatus;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.dispatch.domain.bo.GsAdmissionBo;
import org.dromara.gs.dispatch.domain.bo.GsBatchInviteBo;
import org.dromara.gs.dispatch.domain.bo.GsCandidateBo;
import org.dromara.gs.dispatch.domain.bo.GsInviteBo;
import org.dromara.gs.dispatch.domain.vo.GsAdmissionVo;
import org.dromara.gs.dispatch.domain.vo.GsBatchInviteResultVo;
import org.dromara.gs.dispatch.domain.vo.GsCandidateVo;
import org.dromara.gs.dispatch.domain.vo.GsInvitationVo;
import org.dromara.gs.dispatch.domain.vo.GsInviteResultVo;
import org.dromara.gs.dispatch.service.GsRepeatRule;
import org.dromara.gs.dispatch.service.IGsDispatchService;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsAdmission;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.dromara.gs.invitation.service.GsInvitationService;
import org.dromara.gs.invitation.service.GsInvitationStateMachine;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskOpenService;
import org.dromara.gs.task.service.GsTaskStateMachine;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 派店服务。访问员是平台级表（不受租户过滤），任务、邀请、准入是租户级表，统计只来自当前租户的 gs_task。
 * 分页后的统计一律批量查询，不逐人查
 *
 * @author jin
 */
@Slf4j
@Service
public class GsDispatchServiceImpl implements IGsDispatchService {

    private static final String STALE = GsTaskTransitionService.STALE;
    /** 算作“去过这家门店”的任务状态：已提交答卷之后 */
    private static final List<String> VISITED_STATUSES = List.of(
        GsTaskStatus.SCORING, GsTaskStatus.RESCORING, GsTaskStatus.QC, GsTaskStatus.RETURNED, GsTaskStatus.RELEASED);
    private static final int DEFAULT_EXPIRE_HOURS = 48;

    private final GsTaskMapper taskMapper;
    private final GsRoundMapper roundMapper;
    private final GsVisitorMapper visitorMapper;
    private final GsInvitationMapper invitationMapper;
    private final GsAdmissionMapper admissionMapper;
    private final GsRepeatRule repeatRule;
    private final GsAnswerSheetMapper answerSheetMapper;
    private final GsInvitationService invitationService;
    private final GsTaskOpenService openService;
    private final GsAuditLogService auditLogService;
    private final GsNotifyService notifyService;
    private final TransactionTemplate tx;

    public GsDispatchServiceImpl(GsTaskMapper taskMapper, GsRoundMapper roundMapper, GsVisitorMapper visitorMapper,
                                 GsInvitationMapper invitationMapper, GsAdmissionMapper admissionMapper,
                                 GsRepeatRule repeatRule, GsAnswerSheetMapper answerSheetMapper, GsInvitationService invitationService,
                                 GsTaskOpenService openService, GsAuditLogService auditLogService,
                                 GsNotifyService notifyService, PlatformTransactionManager transactionManager) {
        this.taskMapper = taskMapper;
        this.roundMapper = roundMapper;
        this.visitorMapper = visitorMapper;
        this.invitationMapper = invitationMapper;
        this.admissionMapper = admissionMapper;
        this.repeatRule = repeatRule;
        this.answerSheetMapper = answerSheetMapper;
        this.invitationService = invitationService;
        this.openService = openService;
        this.auditLogService = auditLogService;
        this.notifyService = notifyService;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // ---------------------------------------------------------------- 候选人

    @Override
    public TableDataInfo<GsCandidateVo> candidates(GsCandidateBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        GsTask task = requireTask(bo.getTaskId());
        GsRound round = requireRound(task.getRoundId());
        LambdaQueryWrapper<GsVisitor> lqw = new LambdaQueryWrapper<GsVisitor>()
            .eq(GsVisitor::getStatus, GsVisitorConstants.STATUS_NORMAL)
            .eq(StrUtil.isNotBlank(bo.getCity()), GsVisitor::getCity, bo.getCity())
            .eq(StrUtil.isNotBlank(bo.getAuthStatus()), GsVisitor::getAuthStatus, bo.getAuthStatus())
            // 昵称模糊匹配（转义通配符）；手机号、姓名只做精确匹配，防止用模糊查询枚举个人信息
            .and(StrUtil.isNotBlank(bo.getKeyword()), w -> w
                .apply("nick_name like {0}", "%" + escapeLike(bo.getKeyword().trim()) + "%")
                .or().eq(GsVisitor::getMobile, bo.getKeyword().trim())
                .or().eq(GsVisitor::getRealName, bo.getKeyword().trim()))
            .orderByDesc(GsVisitor::getCompletedCount)
            .orderByAsc(GsVisitor::getVisitorId);
        Page<GsVisitor> page = visitorMapper.selectPage(pageQuery.build(), lqw);
        List<GsVisitor> visitors = page.getRecords();
        List<Long> ids = visitors.stream().map(GsVisitor::getVisitorId).toList();

        Map<Long, BigDecimal> avgPrice = new HashMap<>();
        Map<Long, Date> lastAssigned = new HashMap<>();
        Set<Long> visited = new HashSet<>();
        if (!ids.isEmpty()) {
            // 本租户内历史平均单价、最近承接时间：一条分组查询
            List<Map<String, Object>> stats = taskMapper.selectMaps(new QueryWrapper<GsTask>()
                .select("visitor_id", "avg(final_price) as avg_price", "max(assigned_time) as last_assigned")
                .in("visitor_id", ids).ne("status", GsTaskStatus.CANCELLED)
                .groupBy("visitor_id"));
            for (Map<String, Object> m : stats) {
                Long vid = ((Number) m.get("visitor_id")).longValue();
                Object avg = m.get("avg_price");
                if (avg != null) {
                    avgPrice.put(vid, new BigDecimal(avg.toString()).setScale(2, RoundingMode.HALF_UP));
                }
                lastAssigned.put(vid, toDate(m.get("last_assigned")));
            }
            // 是否去过这家门店
            taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
                    .select(GsTask::getVisitorId)
                    .eq(GsTask::getStoreId, task.getStoreId())
                    .in(GsTask::getVisitorId, ids)
                    .in(GsTask::getStatus, VISITED_STATUSES))
                .forEach(t -> visited.add(t.getVisitorId()));
        }
        Map<Long, String> blocked = repeatRule.blockedReasons(round, ids, new Date());
        // 候选列表也可从历史任务打开，仅在当前能发邀请时展示完整手机号。
        boolean canInvite = GsRoundStatus.RUNNING.equals(round.getStatus())
            && GsTaskStatus.UNASSIGNED.equals(task.getStatus()) && StpUtil.hasPermission("gs:dispatch:invite");
        List<GsCandidateVo> rows = new ArrayList<>(visitors.size());
        for (GsVisitor v : visitors) {
            GsCandidateVo vo = new GsCandidateVo();
            vo.setVisitorId(v.getVisitorId());
            vo.setNickName(v.getNickName());
            if (StrUtil.isNotBlank(v.getMobile())) {
                vo.setMobile(canInvite ? v.getMobile() : DesensitizedUtil.mobilePhone(v.getMobile()));
            }
            vo.setCity(v.getCity());
            vo.setAuthStatus(v.getAuthStatus());
            vo.setCompletedCount(v.getCompletedCount());
            vo.setLastExecutedDate(v.getLastExecutedDate());
            vo.setAvgPrice(avgPrice.get(v.getVisitorId()));
            vo.setLastAssignedTime(lastAssigned.get(v.getVisitorId()));
            vo.setVisitedThisStore(visited.contains(v.getVisitorId()));
            vo.setRepeatBlocked(blocked.containsKey(v.getVisitorId()));
            vo.setRepeatReason(blocked.get(v.getVisitorId()));
            rows.add(vo);
        }
        TableDataInfo<GsCandidateVo> info = TableDataInfo.build(rows);
        info.setTotal(page.getTotal());
        return info;
    }

    // ---------------------------------------------------------------- 发送邀请

    @Override
    public List<GsInviteResultVo> invite(GsInviteBo bo) {
        String tenantId = GsTenantGuard.requireBrandTenant();
        GsTask task = requireTask(bo.getTaskId());
        if (!GsTaskStatus.UNASSIGNED.equals(task.getStatus())) {
            throw new ServiceException("只有待分配的任务才能发送邀请");
        }
        GsRound round = invitationRound(task.getRoundId());
        Set<Long> ids = new LinkedHashSet<>(bo.getVisitorIds());
        Map<Long, GsVisitor> visitors = loadVisitors(ids);
        Map<Long, GsInvitation> active = activeInvitations(List.of(task.getTaskId()), ids)
            .stream().collect(Collectors.toMap(GsInvitation::getVisitorId, Function.identity()));
        int hours = expireHours(round);
        Long sender = LoginHelper.getUserId();

        List<GsInviteResultVo> results = new ArrayList<>(ids.size());
        for (Long vid : ids) {
            results.add(sendInvite(tenantId, task, round, vid, visitors.get(vid), active.get(vid), hours, sender));
        }
        return results;
    }

    @Override
    public List<GsBatchInviteResultVo> batchInvite(GsBatchInviteBo bo) {
        String tenantId = GsTenantGuard.requireBrandTenant();
        GsRound round = invitationRound(bo.getRoundId());
        Set<Long> taskIds = new LinkedHashSet<>(bo.getTaskIds());
        Map<Long, GsTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
                .eq(GsTask::getRoundId, bo.getRoundId())
                .in(GsTask::getTaskId, taskIds))
            .stream().collect(Collectors.toMap(GsTask::getTaskId, Function.identity()));
        Long vid = bo.getVisitorId();
        GsVisitor visitor = loadVisitors(List.of(vid)).get(vid);
        Map<Long, GsInvitation> active = activeInvitations(tasks.keySet(), List.of(vid))
            .stream().collect(Collectors.toMap(GsInvitation::getTaskId, Function.identity()));
        int hours = expireHours(round);
        Long sender = LoginHelper.getUserId();

        List<GsBatchInviteResultVo> results = new ArrayList<>(taskIds.size());
        for (Long taskId : taskIds) {
            GsTask task = tasks.get(taskId);
            if (task == null) {
                results.add(new GsBatchInviteResultVo(taskId, false, "任务不存在或不属于当前轮次"));
            } else if (!GsTaskStatus.UNASSIGNED.equals(task.getStatus())) {
                results.add(new GsBatchInviteResultVo(taskId, false, "只有待分配的任务才能发送邀请"));
            } else {
                GsInviteResultVo result = sendInvite(tenantId, task, round, vid, visitor, active.get(taskId), hours, sender);
                results.add(new GsBatchInviteResultVo(taskId, result.getSuccess(), result.getMessage()));
            }
        }
        return results;
    }

    private GsRound invitationRound(Long roundId) {
        GsRound round = roundMapper.selectById(roundId);
        if (round == null || !GsRoundStatus.RUNNING.equals(round.getStatus())) {
            throw new ServiceException("轮次不在执行中，不能发送新邀请");
        }
        return round;
    }

    private List<GsInvitation> activeInvitations(Collection<Long> taskIds, Collection<Long> visitorIds) {
        if (taskIds.isEmpty()) {
            return List.of();
        }
        return invitationMapper.selectList(new LambdaQueryWrapper<GsInvitation>()
            .in(GsInvitation::getTaskId, taskIds)
            .in(GsInvitation::getVisitorId, visitorIds)
            .in(GsInvitation::getStatus, GsInvitationStatus.ACTIVE));
    }

    /** 两种发邀入口共用，每对任务和访问员独立提交。发邀不改变承接人。 */
    private GsInviteResultVo sendInvite(String tenantId, GsTask task, GsRound round, Long vid, GsVisitor visitor,
                                        GsInvitation previous, int hours, Long sender) {
        if (visitor == null) {
            return result(vid, false, "访问员不存在");
        }
        if (!GsVisitorConstants.STATUS_NORMAL.equals(visitor.getStatus())) {
            return result(vid, false, "访问员已停用或被拉黑");
        }
        try {
            tx.executeWithoutResult(s -> {
                repeatRule.lockAssignment(tenantId, task, vid);
                Date now = new Date();
                repeatRule.requireEligible(task, round, vid, now);
                if (previous != null && !expired(previous, now)) {
                    throw new ServiceException("已有有效邀请");
                }
                createInvitation(task, round, visitor, hours, sender, previous);
            });
            return result(vid, true, "已发送");
        } catch (DuplicateKeyException e) {
            return result(vid, false, "已有有效邀请");
        } catch (ServiceException e) {
            return result(vid, false, e.getMessage());
        }
    }

    private void createInvitation(GsTask task, GsRound round, GsVisitor visitor, int hours, Long sender,
                                  GsInvitation expiredInvitation) {
        // 锁任务行并确认仍是待分配，防止与确认承接人并发
        int rows = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, task.getTaskId())
            .eq(GsTask::getStatus, GsTaskStatus.UNASSIGNED)
            .setSql("status = status"));
        if (rows == 0) {
            throw new ServiceException("任务已不是待分配状态");
        }
        if (expiredInvitation != null) {
            // 与确认承接保持一致，先锁任务、再变更邀请，允许在定时任务处理前重发。
            invitationService.transit(expiredInvitation, GsInvitationStatus.EXPIRED, "邀请过期");
        }
        Date now = new Date();
        GsInvitation inv = new GsInvitation();
        inv.setTaskId(task.getTaskId());
        inv.setRoundId(task.getRoundId());
        inv.setVisitorId(visitor.getVisitorId());
        inv.setStatus(GsInvitationStatus.SENT);
        inv.setSentBy(sender);
        inv.setSentTime(now);
        inv.setExpireTime(new Date(now.getTime() + hours * 3600_000L));
        invitationMapper.insert(inv);
        auditLogService.record(GsAuditLogService.BIZ_INVITATION, inv.getInvitationId(), "send",
            null, Map.of("status", GsInvitationStatus.SENT, "taskId", task.getTaskId(), "visitorId", visitor.getVisitorId()), null);
        notifyService.invitation(visitor, task, round, inv.getInvitationId(), inv.getExpireTime());
    }

    // ---------------------------------------------------------------- 邀请列表

    @Override
    public List<GsInvitationVo> invitations(Long taskId) {
        GsTenantGuard.requireBrandTenant();
        GsTask task = requireTask(taskId);
        List<GsInvitation> list = invitationMapper.selectList(new LambdaQueryWrapper<GsInvitation>()
            .eq(GsInvitation::getTaskId, taskId).orderByDesc(GsInvitation::getInvitationId));
        Map<Long, GsVisitor> visitors = loadVisitors(list.stream().map(GsInvitation::getVisitorId).toList());
        Date now = new Date();
        Set<Long> openVisitors = list.stream()
            .filter(i -> GsInvitationStatus.OPEN.contains(i.getStatus()) && !expired(i, now))
            .map(GsInvitation::getVisitorId).collect(Collectors.toSet());
        Map<Long, String> blocked = openVisitors.isEmpty() ? Map.of()
            : repeatRule.blockedReasons(requireRound(task.getRoundId()), openVisitors, now);
        List<GsInvitationVo> rows = new ArrayList<>(list.size());
        for (GsInvitation inv : list) {
            GsInvitationVo vo = new GsInvitationVo();
            vo.setInvitationId(inv.getInvitationId());
            vo.setTaskId(inv.getTaskId());
            vo.setRoundId(inv.getRoundId());
            vo.setVisitorId(inv.getVisitorId());
            vo.setVisitorName(displayName(visitors.get(inv.getVisitorId())));
            vo.setStatus(expired(inv, now) ? GsInvitationStatus.EXPIRED : inv.getStatus());
            if (GsInvitationStatus.OPEN.contains(vo.getStatus())) {
                vo.setBlockedReason(blocked.get(inv.getVisitorId()));
            }
            vo.setSentTime(inv.getSentTime());
            vo.setExpireTime(inv.getExpireTime());
            vo.setRespondTime(inv.getRespondTime());
            rows.add(vo);
        }
        return rows;
    }

    // ---------------------------------------------------------------- 确认承接人

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void select(Long invitationId) {
        String tenantId = GsTenantGuard.requireBrandTenant();
        GsInvitation inv = invitationService.require(invitationId);
        repeatRule.lockAssignment(tenantId, requireTask(inv.getTaskId()), inv.getVisitorId());
        // 再拿与 markAdmission 相同的 (轮次, 访问员) 咨询锁，两者串行：
        // 否则准入标记未提交时确认承接，tryOpen 读不到准入，任务会永久停在待准入。
        // 保持准入锁在任务行锁之前，与 markAdmission 一致，避免死锁。
        admissionMapper.lockKey(inv.getRoundId() + ":" + inv.getVisitorId());
        // 锁任务行并确认仍是待分配（与发邀请、接受、撤回并发时串行）
        int rows = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, inv.getTaskId())
            .eq(GsTask::getStatus, GsTaskStatus.UNASSIGNED)
            .setSql("status = status"));
        if (rows == 0) {
            requireTask(inv.getTaskId());
            throw new ServiceException("任务已被分配或不是待分配状态");
        }
        GsTask task = requireTask(inv.getTaskId());
        if (!GsInvitationStatus.ACCEPTED.equals(inv.getStatus())) {
            throw new ServiceException("只有已接受的邀请才能确认承接人");
        }
        GsVisitor visitor = visitorMapper.selectById(inv.getVisitorId());
        if (visitor == null || !GsVisitorConstants.STATUS_NORMAL.equals(visitor.getStatus())) {
            throw new ServiceException("访问员已停用或被拉黑，不能确认");
        }
        GsRound round = roundMapper.selectById(task.getRoundId());
        Date now = new Date();
        repeatRule.requireEligible(task, round, inv.getVisitorId(), now);
        if (answerSheetMapper.exists(new LambdaQueryWrapper<GsAnswerSheet>()
            .eq(GsAnswerSheet::getTaskId, task.getTaskId())
            .eq(GsAnswerSheet::getVisitorId, inv.getVisitorId())
            .eq(GsAnswerSheet::getStatus, GsSheetStatus.RETURNED))) {
            throw new ServiceException("该访问员在此任务有已收回的补正答卷，请另派访问员");
        }
        GsTaskStateMachine.transit(task.getStatus(), GsTaskStatus.GATED);
        if (!invitationService.transit(inv, GsInvitationStatus.SELECTED, null)) {
            throw new ServiceException(STALE);
        }
        int updated = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, task.getTaskId())
            .eq(GsTask::getStatus, GsTaskStatus.UNASSIGNED)
            .set(GsTask::getStatus, GsTaskStatus.GATED)
            .set(GsTask::getVisitorId, inv.getVisitorId())
            .set(GsTask::getAssignedTime, now));
        if (updated == 0) {
            throw new ServiceException(STALE);
        }
        Map<String, Object> after = new java.util.LinkedHashMap<>();
        after.put("status", GsTaskStatus.GATED);
        after.put("visitorId", inv.getVisitorId());
        auditLogService.record(GsAuditLogService.BIZ_TASK, task.getTaskId(), "assign",
            Map.of("status", GsTaskStatus.UNASSIGNED), after, null);

        // 其他还有效的邀请（已发出、已接受）转为未选中并通知
        List<GsInvitation> others = invitationMapper.selectList(new LambdaQueryWrapper<GsInvitation>()
            .eq(GsInvitation::getTaskId, task.getTaskId())
            .ne(GsInvitation::getInvitationId, inv.getInvitationId())
            .in(GsInvitation::getStatus, GsInvitationStatus.OPEN));
        if (!others.isEmpty()) {
            Map<Long, GsVisitor> visitors = loadVisitors(others.stream().map(GsInvitation::getVisitorId).toList());
            for (GsInvitation o : others) {
                if (invitationService.transit(o, GsInvitationStatus.UNSELECTED, null)) {
                    notifyService.unselected(visitors.get(o.getVisitorId()), task, round, o.getInvitationId());
                }
            }
        }
        // 开放规则
        task.setStatus(GsTaskStatus.GATED);
        task.setVisitorId(inv.getVisitorId());
        openService.tryOpen(task);
    }

    // ---------------------------------------------------------------- 撤销

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long invitationId) {
        GsTenantGuard.requireBrandTenant();
        GsInvitation inv = invitationService.require(invitationId);
        if (!GsInvitationStateMachine.canManualRevoke(inv.getStatus())) {
            throw new ServiceException("只有已发出或已接受的邀请可以撤销");
        }
        if (!invitationService.transit(inv, GsInvitationStatus.REVOKED, null)) {
            throw new ServiceException("邀请状态已变化，请刷新");
        }
    }

    // ---------------------------------------------------------------- 准入

    @Override
    public List<GsAdmissionVo> admissions(Long roundId) {
        GsTenantGuard.requireBrandTenant();
        requireRound(roundId);
        List<Map<String, Object>> groups = taskMapper.selectMaps(new QueryWrapper<GsTask>()
            .select("visitor_id", "count(*) as task_count")
            .eq("round_id", roundId).isNotNull("visitor_id").ne("status", GsTaskStatus.CANCELLED)
            .groupBy("visitor_id").orderByAsc("visitor_id"));
        List<Long> ids = groups.stream().map(m -> ((Number) m.get("visitor_id")).longValue()).toList();
        Map<Long, GsVisitor> visitors = loadVisitors(ids);
        Map<Long, GsAdmission> admissions = ids.isEmpty() ? Map.of()
            : admissionMapper.selectList(new LambdaQueryWrapper<GsAdmission>()
                    .eq(GsAdmission::getRoundId, roundId).in(GsAdmission::getVisitorId, ids))
                .stream().collect(Collectors.toMap(GsAdmission::getVisitorId, Function.identity()));
        List<GsAdmissionVo> rows = new ArrayList<>(groups.size());
        for (Map<String, Object> g : groups) {
            Long vid = ((Number) g.get("visitor_id")).longValue();
            GsVisitor v = visitors.get(vid);
            GsAdmission a = admissions.get(vid);
            GsAdmissionVo vo = new GsAdmissionVo();
            vo.setVisitorId(vid);
            vo.setVisitorName(displayName(v));
            vo.setAuthStatus(v == null ? null : v.getAuthStatus());
            vo.setPassed(a != null && Boolean.TRUE.equals(a.getPassed()));
            vo.setPassedTime(a == null ? null : a.getPassedTime());
            vo.setTaskCount(((Number) g.get("task_count")).intValue());
            rows.add(vo);
        }
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markAdmission(GsAdmissionBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = requireRound(bo.getRoundId());
        if (GsRoundStatus.FINISHED.equals(round.getStatus())) {
            throw new ServiceException("轮次已完结，不能标记准入");
        }
        if (!visitorMapper.exists(new LambdaQueryWrapper<GsVisitor>().eq(GsVisitor::getVisitorId, bo.getVisitorId()))) {
            throw new ServiceException("访问员不存在");
        }
        // 同一人同一轮串行化，避免并发插入撞唯一索引
        admissionMapper.lockKey(bo.getRoundId() + ":" + bo.getVisitorId());
        Date now = new Date();
        Long operator = LoginHelper.getUserId();
        GsAdmission exist = admissionMapper.selectOne(new LambdaQueryWrapper<GsAdmission>()
            .eq(GsAdmission::getRoundId, bo.getRoundId()).eq(GsAdmission::getVisitorId, bo.getVisitorId()), false);
        if (exist == null) {
            GsAdmission a = new GsAdmission();
            a.setRoundId(bo.getRoundId());
            a.setVisitorId(bo.getVisitorId());
            a.setPassed(true);
            a.setPassedTime(now);
            a.setSource("manual");
            a.setOperator(operator);
            admissionMapper.insert(a);
            auditLogService.record(GsAuditLogService.BIZ_ADMISSION, a.getAdmissionId(), "pass", null,
                Map.of("roundId", bo.getRoundId(), "visitorId", bo.getVisitorId()), null);
        } else if (!Boolean.TRUE.equals(exist.getPassed())) {
            admissionMapper.update(null, new LambdaUpdateWrapper<GsAdmission>()
                .eq(GsAdmission::getAdmissionId, exist.getAdmissionId())
                .set(GsAdmission::getPassed, true)
                .set(GsAdmission::getPassedTime, now)
                .set(GsAdmission::getSource, "manual")
                .set(GsAdmission::getOperator, operator));
            auditLogService.record(GsAuditLogService.BIZ_ADMISSION, exist.getAdmissionId(), "pass",
                Map.of("passed", false), Map.of("passed", true), null);
        }
        // 推进该访问员本轮的待准入任务
        List<GsTask> gated = taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
            .eq(GsTask::getRoundId, bo.getRoundId())
            .eq(GsTask::getVisitorId, bo.getVisitorId())
            .eq(GsTask::getStatus, GsTaskStatus.GATED));
        for (GsTask t : gated) {
            openService.tryOpen(t);
        }
    }

    // ---------------------------------------------------------------- 辅助

    /** 回复截止时间只影响尚未响应的邀请。 */
    private static boolean expired(GsInvitation inv, Date now) {
        return GsInvitationStatus.SENT.equals(inv.getStatus()) && inv.getExpireTime() != null
            && !inv.getExpireTime().after(now);
    }

    private GsTask requireTask(Long taskId) {
        GsTask task = taskId == null ? null : taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("任务不存在");
        }
        return task;
    }

    private GsRound requireRound(Long roundId) {
        GsRound round = roundId == null ? null : roundMapper.selectById(roundId);
        if (round == null) {
            throw new ServiceException("轮次不存在");
        }
        return round;
    }

    private Map<Long, GsVisitor> loadVisitors(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return visitorMapper.selectList(new LambdaQueryWrapper<GsVisitor>().in(GsVisitor::getVisitorId, new HashSet<>(ids)))
            .stream().collect(Collectors.toMap(GsVisitor::getVisitorId, Function.identity()));
    }

    /** 邀请时限随轮次发布固定。旧轮次快照缺项时使用默认时限。 */
    static int expireHours(GsRound round) {
        if (StrUtil.isBlank(round.getConfigSnapshot())) {
            return DEFAULT_EXPIRE_HOURS;
        }
        JsonNode node = QuestionnaireJson.read(round.getConfigSnapshot()).get("invitationExpireHours");
        if (node == null) {
            return DEFAULT_EXPIRE_HOURS;
        }
        if (!node.isIntegralNumber() || !node.canConvertToInt()) {
            throw new ServiceException("轮次配置中的邀请有效期不正确");
        }
        return node.asInt();
    }

    /** 转义 LIKE 通配符与转义符本身 */
    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String displayName(GsVisitor v) {
        if (v == null) {
            return null;
        }
        return StrUtil.isNotBlank(v.getNickName()) ? v.getNickName() : v.getRealName();
    }

    private static GsInviteResultVo result(Long visitorId, boolean success, String message) {
        GsInviteResultVo vo = new GsInviteResultVo();
        vo.setVisitorId(visitorId);
        vo.setSuccess(success);
        vo.setMessage(message);
        return vo;
    }

    private static Date toDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Date d) {
            return new Date(d.getTime());
        }
        if (value instanceof java.time.LocalDateTime ldt) {
            return java.util.Date.from(ldt.atZone(java.time.ZoneId.systemDefault()).toInstant());
        }
        return null;
    }
}
