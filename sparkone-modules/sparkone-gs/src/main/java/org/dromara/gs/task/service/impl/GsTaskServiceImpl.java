package org.dromara.gs.task.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.audit.mapper.GsAuditLogMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsPriceAdjust;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.domain.bo.GsPriceBo;
import org.dromara.gs.task.domain.bo.GsTaskBo;
import org.dromara.gs.task.domain.vo.GsAuditLogVo;
import org.dromara.gs.task.domain.vo.GsPriceAdjustVo;
import org.dromara.gs.task.domain.vo.GsPriceResultVo;
import org.dromara.gs.task.domain.vo.GsTaskDetailVo;
import org.dromara.gs.task.domain.vo.GsTaskVo;
import org.dromara.gs.task.domain.vo.GsDispatchPageVo;
import org.dromara.gs.task.mapper.GsPriceAdjustMapper;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsDispatchProgress;
import org.dromara.gs.task.service.GsPriceRule;
import org.dromara.gs.task.service.GsTaskStateMachine;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.dromara.gs.task.service.IGsTaskService;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 单店任务服务。gs_task、gs_price_adjust 等都是租户级表，这里不写 tenant_id 条件
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsTaskServiceImpl implements IGsTaskService {

    private static final String STALE = GsTaskTransitionService.STALE;
    private static final BigDecimal DEFAULT_APPROVAL_RATIO = new BigDecimal("30");
    private static final String PENDING = "pending";
    private static final String APPROVED = "approved";
    private static final String REJECTED = "rejected";

    private final GsTaskMapper baseMapper;
    private final GsPriceAdjustMapper priceAdjustMapper;
    private final GsRoundMapper roundMapper;
    private final GsVisitorMapper visitorMapper;
    private final GsAuditLogMapper auditLogMapper;
    private final GsAuditLogService auditLogService;
    private final GsTaskTransitionService transitionService;
    private final GsDispatchProgress dispatchProgress;

    @Override
    public TableDataInfo<GsTaskVo> selectPage(GsTaskBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        if (bo.isPendingPriceApproval()) {
            StpUtil.checkPermission("gs:task:priceApprove");
        }
        GsDispatchProgress.Progress progress = loadProgress(bo);
        return pageTasks(taskFilter(bo, progress, bo.isPendingPriceApproval()), progress, pageQuery);
    }

    @Override
    public long pendingPriceCount(GsTaskBo bo) {
        GsTenantGuard.requireBrandTenant();
        return baseMapper.selectCount(taskFilter(bo, loadProgress(bo), true));
    }

    @Override
    public Map<String, Long> selectStatusCounts(Long projectId, Long roundId, boolean includeProgress) {
        GsTenantGuard.requireBrandTenant();
        if (includeProgress) {
            GsDispatchProgress.Progress progress = dispatchProgress.load(projectId, roundId);
            return baseMapper.selectList(new LambdaQueryWrapper<GsTask>()
                    .select(GsTask::getTaskId, GsTask::getStatus)
                    .eq(GsTask::getProjectId, projectId).eq(GsTask::getRoundId, roundId))
                .stream().collect(Collectors.groupingBy(progress::stage, Collectors.counting()));
        }
        return baseMapper.selectMaps(new QueryWrapper<GsTask>()
                .select("status", "count(*) as cnt")
                .eq("project_id", projectId)
                .eq(roundId != null, "round_id", roundId)
                .groupBy("status"))
            .stream().collect(Collectors.toMap(row -> (String) row.get("status"), row -> ((Number) row.get("cnt")).longValue()));
    }

    @Override
    public TableDataInfo<GsTaskVo> selectDispatchPage(Long roundId, boolean onlyUnassigned, String city, String keyword,
                                                      PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = roundMapper.selectById(roundId);
        if (round == null || !GsRoundStatus.RUNNING.equals(round.getStatus())) {
            return TableDataInfo.build(List.of());
        }
        return pageTasks(dispatchFilter(roundId, city, keyword)
            .eq(onlyUnassigned, GsTask::getStatus, GsTaskStatus.UNASSIGNED), null, pageQuery);
    }

    @Override
    public GsDispatchPageVo selectDispatchStagePage(Long roundId, String stage, String city, String keyword, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = roundMapper.selectById(roundId);
        if (round == null || !GsRoundStatus.RUNNING.equals(round.getStatus())) {
            return new GsDispatchPageVo(TableDataInfo.build(List.of()), Map.of());
        }
        GsDispatchProgress.Progress progress = dispatchProgress.load(round.getProjectId(), roundId);
        LambdaQueryWrapper<GsTask> query = dispatchFilter(roundId, city, keyword);
        Map<String, Long> counts = baseMapper.selectList(dispatchFilter(roundId, city, keyword)
                .select(GsTask::getTaskId, GsTask::getStatus))
            .stream().collect(Collectors.groupingBy(task -> dispatchGroup(progress.stage(task)), Collectors.counting()));
        switch (stage) {
            case "all" -> { }
            case "unassigned", "awaiting_reply", "awaiting_selection" -> progress.filter(query, List.of(stage));
            case "assigned" -> query.notIn(GsTask::getStatus, GsTaskStatus.UNASSIGNED, GsTaskStatus.CANCELLED);
            default -> throw new ServiceException("无效的派店阶段");
        }
        return new GsDispatchPageVo(pageTasks(query, progress, pageQuery), counts);
    }

    private static String dispatchGroup(String stage) {
        return switch (stage) {
            case "unassigned", "awaiting_reply", "awaiting_selection", "cancelled" -> stage;
            default -> "assigned";
        };
    }

    private LambdaQueryWrapper<GsTask> dispatchFilter(Long roundId, String city, String keyword) {
        LambdaQueryWrapper<GsTask> query = new LambdaQueryWrapper<GsTask>().eq(GsTask::getRoundId, roundId);
        if (StrUtil.isNotBlank(city)) {
            query.like(GsTask::getCity, literalKeyword(city));
        }
        if (StrUtil.isNotBlank(keyword)) {
            String term = literalKeyword(keyword);
            query.and(w -> w.like(GsTask::getStoreName, term).or().like(GsTask::getStoreCode, term));
        }
        return query;
    }

    /** 门店名称和编码中的下划线、百分号按普通字符匹配。 */
    private static String literalKeyword(String value) {
        return value.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private TableDataInfo<GsTaskVo> pageTasks(LambdaQueryWrapper<GsTask> query, GsDispatchProgress.Progress progress,
                                             PageQuery pageQuery) {
        Page<GsTask> page = baseMapper.selectPage(pageQuery.build(), query.orderByDesc(GsTask::getTaskId));
        TableDataInfo<GsTaskVo> info = TableDataInfo.build(toVos(page.getRecords(), progress));
        info.setTotal(page.getTotal());
        return info;
    }

    private GsDispatchProgress.Progress loadProgress(GsTaskBo bo) {
        return bo.isDispatchProgress()
            ? dispatchProgress.load(bo.getProjectId(), bo.getRoundId()) : null;
    }

    /** 计数和分页共用查询条件，待调价审批不改变任务状态。 */
    private LambdaQueryWrapper<GsTask> taskFilter(GsTaskBo bo, GsDispatchProgress.Progress progress, boolean pendingPrice) {
        LambdaQueryWrapper<GsTask> lqw = new LambdaQueryWrapper<GsTask>()
            .eq(bo.getProjectId() != null, GsTask::getProjectId, bo.getProjectId())
            .eq(bo.getRoundId() != null, GsTask::getRoundId, bo.getRoundId())
            .eq(StrUtil.isNotBlank(bo.getStatus()), GsTask::getStatus, bo.getStatus())
            .eq(StrUtil.isNotBlank(bo.getCity()), GsTask::getCity, bo.getCity())
            .eq(StrUtil.isNotBlank(bo.getRegion()), GsTask::getRegion, bo.getRegion())
            .like(StrUtil.isNotBlank(bo.getStoreCode()), GsTask::getStoreCode, bo.getStoreCode())
            .eq(bo.getVisitorId() != null, GsTask::getVisitorId, bo.getVisitorId());
        if (StrUtil.isNotBlank(bo.getKeyword())) {
            String term = literalKeyword(bo.getKeyword());
            lqw.and(w -> w.like(GsTask::getStoreName, term).or().like(GsTask::getStoreCode, term));
        }
        if (pendingPrice) {
            lqw.notIn(GsTask::getStatus, GsTaskStatus.RELEASED, GsTaskStatus.CANCELLED);
            String pending = "select 1 from gs_price_adjust pa where pa.task_id = gs_task.task_id and pa.status = {0}";
            if (LoginHelper.isSuperAdmin()) {
                lqw.exists(pending, PENDING);
            } else {
                lqw.exists(pending + " and (pa.applicant is null or pa.applicant <> {1})", PENDING, LoginHelper.getUserId());
            }
        }
        if (progress != null) {
            progress.filter(lqw, bo.getStatuses());
        } else if (bo.getStatuses() != null && !bo.getStatuses().isEmpty()) {
            lqw.in(GsTask::getStatus, bo.getStatuses());
        }
        return lqw;
    }

    @Override
    public GsTaskDetailVo selectById(Long taskId) {
        GsTenantGuard.requireBrandTenant();
        GsTask task = requireTask(taskId);
        GsTaskVo base = toVos(List.of(task), null).get(0);
        GsTaskDetailVo vo = new GsTaskDetailVo();
        copy(base, vo);
        List<GsPriceAdjust> adjusts = priceAdjustMapper.selectList(new LambdaQueryWrapper<GsPriceAdjust>()
            .eq(GsPriceAdjust::getTaskId, taskId).orderByDesc(GsPriceAdjust::getAdjustId));
        for (GsPriceAdjust a : adjusts) {
            GsPriceAdjustVo av = new GsPriceAdjustVo();
            av.setAdjustId(a.getAdjustId());
            av.setOldPrice(a.getOldPrice());
            av.setNewPrice(a.getNewPrice());
            av.setRatio(a.getRatio());
            av.setReason(a.getReason());
            av.setStatus(a.getStatus());
            av.setApplicant(a.getApplicant());
            av.setApprover(a.getApprover());
            av.setApproveTime(a.getApproveTime());
            av.setApproveRemark(a.getApproveRemark());
            av.setCreateTime(a.getCreateTime());
            vo.getPriceAdjusts().add(av);
        }
        Set<Long> adjustIds = adjusts.stream().map(GsPriceAdjust::getAdjustId).collect(Collectors.toSet());
        LambdaQueryWrapper<GsAuditLog> logQuery = new LambdaQueryWrapper<GsAuditLog>()
            .and(w -> {
                w.nested(x -> x.eq(GsAuditLog::getBizType, GsAuditLogService.BIZ_TASK).eq(GsAuditLog::getBizId, taskId));
                if (!adjustIds.isEmpty()) {
                    w.or(x -> x.eq(GsAuditLog::getBizType, GsAuditLogService.BIZ_PRICE).in(GsAuditLog::getBizId, adjustIds));
                }
            })
            .orderByDesc(GsAuditLog::getOperTime).orderByDesc(GsAuditLog::getLogId);
        for (GsAuditLog l : auditLogMapper.selectList(logQuery)) {
            GsAuditLogVo lv = new GsAuditLogVo();
            lv.setAction(l.getAction());
            lv.setReason(l.getReason());
            lv.setOperator(l.getOperator());
            lv.setOperTime(l.getOperTime());
            lv.setBeforeValue(l.getBeforeValue());
            lv.setAfterValue(l.getAfterValue());
            vo.getAuditLogs().add(lv);
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GsPriceResultVo adjustPrice(Long taskId, GsPriceBo bo) {
        GsTenantGuard.requireBrandTenant();
        // 先锁任务行（与取消、审批争同一把锁，加锁顺序统一为 任务 再 调价记录），并取最新数据
        GsTask task = lockTask(taskId, "任务已放行或已取消，不能调价");
        if (priceAdjustMapper.exists(new LambdaQueryWrapper<GsPriceAdjust>()
            .eq(GsPriceAdjust::getTaskId, taskId).eq(GsPriceAdjust::getStatus, PENDING))) {
            throw new ServiceException("该任务已有待审批的调价，请先处理");
        }
        BigDecimal newPrice = bo.getNewPrice().setScale(2);
        BigDecimal threshold = approvalRatio(task.getRoundId());
        boolean needApproval = GsPriceRule.needApproval(task.getBasePrice(), newPrice, threshold);
        GsPriceAdjust adj = new GsPriceAdjust();
        adj.setTaskId(taskId);
        adj.setOldPrice(task.getFinalPrice());
        adj.setNewPrice(newPrice);
        adj.setRatio(GsPriceRule.ratio(task.getBasePrice(), newPrice));
        adj.setReason(bo.getReason().trim());
        adj.setApplicant(currentUserId());
        if (needApproval) {
            adj.setStatus(PENDING);
            try {
                priceAdjustMapper.insert(adj);
            } catch (DuplicateKeyException e) {
                throw new ServiceException("该任务已有待审批的调价，请先处理");
            }
            auditLogService.record(GsAuditLogService.BIZ_PRICE, adj.getAdjustId(), "apply",
                Map.of("finalPrice", task.getFinalPrice()), Map.of("newPrice", newPrice, "status", PENDING), adj.getReason());
            return new GsPriceResultVo(false, adj.getAdjustId());
        }
        adj.setStatus(APPROVED);
        priceAdjustMapper.insert(adj);
        // 带旧价格与非终态条件，并发调价只有一个成功
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, taskId)
            .eq(GsTask::getFinalPrice, task.getFinalPrice())
            .notIn(GsTask::getStatus, GsTaskStatus.RELEASED, GsTaskStatus.CANCELLED)
            .set(GsTask::getFinalPrice, newPrice));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        auditLogService.record(GsAuditLogService.BIZ_PRICE, adj.getAdjustId(), "apply",
            Map.of("finalPrice", task.getFinalPrice()), Map.of("finalPrice", newPrice, "status", APPROVED), adj.getReason());
        return new GsPriceResultVo(true, adj.getAdjustId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approve(Long adjustId, String remark) {
        GsTenantGuard.requireBrandTenant();
        GsPriceAdjust adj = requireAdjust(adjustId);
        checkPriceApprover(adj);
        // 先锁任务行再改调价记录，顺序与取消一致，避免死锁
        GsTask task = lockTask(adj.getTaskId(), "任务已放行或已取消，不能审批");
        decide(adj, APPROVED, remark);
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, task.getTaskId())
            .notIn(GsTask::getStatus, GsTaskStatus.RELEASED, GsTaskStatus.CANCELLED)
            .set(GsTask::getFinalPrice, adj.getNewPrice()));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        auditLogService.record(GsAuditLogService.BIZ_PRICE, adjustId, "approve",
            Map.of("finalPrice", task.getFinalPrice(), "status", PENDING),
            Map.of("finalPrice", adj.getNewPrice(), "status", APPROVED), remark);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long adjustId, String remark) {
        GsTenantGuard.requireBrandTenant();
        GsPriceAdjust adj = requireAdjust(adjustId);
        checkPriceApprover(adj);
        decide(adj, REJECTED, remark);
        auditLogService.record(GsAuditLogService.BIZ_PRICE, adjustId, "reject",
            Map.of("status", PENDING), Map.of("status", REJECTED), remark);
    }

    /** 只有平台超管可以通过或驳回本人发起的调价。 */
    static void checkPriceApprover(GsPriceAdjust adj) {
        Long me = LoginHelper.getUserId();
        if (me != null && me.equals(adj.getApplicant()) && !LoginHelper.isSuperAdmin()) {
            throw new ServiceException("不能审批自己提交的调价");
        }
    }

    /** 审批决定：条件更新确保记录仍为 pending */
    private void decide(GsPriceAdjust adj, String status, String remark) {
        int rows = priceAdjustMapper.update(null, new LambdaUpdateWrapper<GsPriceAdjust>()
            .eq(GsPriceAdjust::getAdjustId, adj.getAdjustId())
            .eq(GsPriceAdjust::getStatus, PENDING)
            .set(GsPriceAdjust::getStatus, status)
            .set(GsPriceAdjust::getApprover, currentUserId())
            .set(GsPriceAdjust::getApproveTime, new Date())
            .set(GsPriceAdjust::getApproveRemark, StrUtil.isBlank(remark) ? null : remark.trim()));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long taskId, String reason) {
        GsTenantGuard.requireBrandTenant();
        transitionService.cancel(requireTask(taskId), reason.trim());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long taskId, String reason) {
        GsTenantGuard.requireBrandTenant();
        transitionService.withdraw(requireTask(taskId), reason.trim());
    }

    private GsTask requireTask(Long taskId) {
        GsTask task = taskId == null ? null : baseMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("任务不存在");
        }
        return task;
    }

    /**
     * 锁任务行：对非终态任务做一次空更新取得行锁直到事务结束，返回加锁后的最新数据。
     * 任务不存在报“任务不存在”，已是终态报 terminalMessage
     */
    private GsTask lockTask(Long taskId, String terminalMessage) {
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, taskId)
            .notIn(GsTask::getStatus, GsTaskStatus.RELEASED, GsTaskStatus.CANCELLED)
            .setSql("status = status"));
        if (rows == 0) {
            requireTask(taskId);
            throw new ServiceException(terminalMessage);
        }
        return requireTask(taskId);
    }

    private GsPriceAdjust requireAdjust(Long adjustId) {
        GsPriceAdjust adj = adjustId == null ? null : priceAdjustMapper.selectById(adjustId);
        if (adj == null) {
            throw new ServiceException("调价记录不存在");
        }
        return adj;
    }

    /** 审批比例取轮次发布时的快照，没有快照时用默认值 */
    private BigDecimal approvalRatio(Long roundId) {
        GsRound round = roundMapper.selectById(roundId);
        if (round != null && StrUtil.isNotBlank(round.getConfigSnapshot())) {
            JsonNode node = QuestionnaireJson.read(round.getConfigSnapshot()).path("priceApprovalRatio");
            if (node.isNumber()) {
                return node.decimalValue();
            }
        }
        return DEFAULT_APPROVAL_RATIO;
    }

    private static Long currentUserId() {
        try {
            return LoginHelper.getUserId();
        } catch (Exception e) {
            return null;
        }
    }

    private static void copy(GsTaskVo from, GsTaskVo to) {
        to.setTaskId(from.getTaskId());
        to.setRoundId(from.getRoundId());
        to.setRoundName(from.getRoundName());
        to.setStoreId(from.getStoreId());
        to.setStoreCode(from.getStoreCode());
        to.setStoreName(from.getStoreName());
        to.setProvince(from.getProvince());
        to.setCity(from.getCity());
        to.setRegion(from.getRegion());
        to.setSubRegion(from.getSubRegion());
        to.setAddress(from.getAddress());
        to.setBasePrice(from.getBasePrice());
        to.setFinalPrice(from.getFinalPrice());
        to.setVisitorId(from.getVisitorId());
        to.setVisitorName(from.getVisitorName());
        to.setStatus(from.getStatus());
        to.setCurrentStep(from.getCurrentStep());
        to.setReadyTime(from.getReadyTime());
        to.setCancelReason(from.getCancelReason());
        to.setCreateTime(from.getCreateTime());
    }

    private List<GsTaskVo> toVos(List<GsTask> tasks, GsDispatchProgress.Progress progress) {
        List<GsTaskVo> list = new ArrayList<>(tasks.size());
        if (tasks.isEmpty()) {
            return list;
        }
        Set<Long> roundIds = tasks.stream().map(GsTask::getRoundId).collect(Collectors.toSet());
        Set<Long> visitorIds = tasks.stream().map(GsTask::getVisitorId).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> roundNames = roundMapper.selectByIds(roundIds).stream()
            .collect(Collectors.toMap(GsRound::getRoundId, GsRound::getRoundName));
        Map<Long, GsVisitor> visitors = new HashMap<>();
        if (!visitorIds.isEmpty()) {
            for (GsVisitor v : visitorMapper.selectByIds(visitorIds)) {
                visitors.put(v.getVisitorId(), v);
            }
        }
        for (GsTask t : tasks) {
            GsTaskVo vo = new GsTaskVo();
            vo.setTaskId(t.getTaskId());
            vo.setRoundId(t.getRoundId());
            vo.setRoundName(roundNames.get(t.getRoundId()));
            vo.setStoreId(t.getStoreId());
            vo.setStoreCode(t.getStoreCode());
            vo.setStoreName(t.getStoreName());
            vo.setProvince(t.getProvince());
            vo.setCity(t.getCity());
            vo.setRegion(t.getRegion());
            vo.setSubRegion(t.getSubRegion());
            vo.setAddress(t.getAddress());
            vo.setBasePrice(t.getBasePrice());
            vo.setFinalPrice(t.getFinalPrice());
            vo.setVisitorId(t.getVisitorId());
            GsVisitor visitor = visitors.get(t.getVisitorId());
            vo.setVisitorName(visitor == null ? null : displayName(visitor));
            vo.setStatus(t.getStatus());
            vo.setCurrentStep(t.getCurrentStep());
            vo.setReadyTime(t.getReadyTime());
            vo.setCancelReason(t.getCancelReason());
            vo.setCreateTime(t.getCreateTime());
            list.add(vo);
        }
        if (progress != null) {
            dispatchProgress.decorate(progress, list, visitors);
        }
        return list;
    }

    /** 昵称，没有昵称时用打码手机号 */
    public static String displayName(GsVisitor v) {
        if (StrUtil.isNotBlank(v.getNickName())) {
            return v.getNickName();
        }
        String m = v.getMobile();
        if (m != null && m.length() >= 7) {
            return m.substring(0, 3) + "****" + m.substring(m.length() - 4);
        }
        return m;
    }
}
