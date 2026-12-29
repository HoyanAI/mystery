package org.dromara.gs.settlement.service;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.DesensitizedUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.appeal.GsAppealRules;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.review.domain.GsSettlementItem;
import org.dromara.gs.review.mapper.GsSettlementItemMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.domain.vo.GsRoundOptionVo;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.settlement.GsSettlementRules;
import org.dromara.gs.settlement.domain.GsSettlementBatch;
import org.dromara.gs.settlement.domain.bo.GsBatchBo;
import org.dromara.gs.settlement.domain.bo.GsBatchQueryBo;
import org.dromara.gs.settlement.domain.bo.GsCompensationBo;
import org.dromara.gs.settlement.domain.bo.GsSettlementQueryBo;
import org.dromara.gs.settlement.domain.vo.GsSettlementBatchDetailVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementBatchVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementDetailExportVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementExportData;
import org.dromara.gs.settlement.domain.vo.GsSettlementItemVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementPendingVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementVisitorOptionVo;
import org.dromara.gs.settlement.domain.vo.GsCompensationTaskOptionVo;
import org.dromara.gs.settlement.domain.vo.GsSettlementSummaryExportVo;
import org.dromara.gs.settlement.mapper.GsSettlementBatchMapper;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 结算（员工端）：条目查询、手工补偿、生成工资表批次、批次查询与导出。
 * 条目、批次、任务、轮次都是租户级表，员工须先切换到品牌租户；访问员姓名与手机号来自平台级表 gs_visitor。
 * 生成批次在一个事务里完成，并用事务级咨询锁串行化同租户的并发生成
 *
 * @author jin
 */
@Service
@RequiredArgsConstructor
public class GsSettlementService {

    private static final String STALE = "状态已变化，请刷新";

    private final GsSettlementItemMapper itemMapper;
    private final GsSettlementBatchMapper batchMapper;
    private final GsTaskMapper taskMapper;
    private final GsRoundMapper roundMapper;
    private final GsVisitorMapper visitorMapper;
    private final GsAuditLogService auditLogService;
    private final GsAnswerSheetMapper sheetMapper;

    // ---------------------------------------------------------------- 条目

    /** 条目分页：每行带访问员实名、打码手机号、门店、轮次、批次号 */
    public TableDataInfo<GsSettlementItemVo> items(GsSettlementQueryBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        Page<GsSettlementItem> page = itemMapper.selectPage(pageQuery.build(), new LambdaQueryWrapper<GsSettlementItem>()
            .eq(bo.getRoundId() != null, GsSettlementItem::getRoundId, bo.getRoundId())
            .eq(bo.getVisitorId() != null, GsSettlementItem::getVisitorId, bo.getVisitorId())
            .eq(StrUtil.isNotBlank(bo.getStatus()), GsSettlementItem::getStatus, bo.getStatus())
            .eq(StrUtil.isNotBlank(bo.getKind()), GsSettlementItem::getKind, bo.getKind())
            .orderByDesc(GsSettlementItem::getItemId));
        List<GsSettlementItem> records = page.getRecords();
        Map<Long, GsVisitor> visitors = visitorsOf(records.stream().map(GsSettlementItem::getVisitorId).toList());
        Map<Long, GsTask> tasks = tasksOf(records.stream().map(GsSettlementItem::getTaskId).toList());
        Map<Long, GsRound> rounds = roundsOf(records.stream().map(GsSettlementItem::getRoundId).toList());
        Map<Long, GsSettlementBatch> batches = batchesOf(records.stream().map(GsSettlementItem::getBatchId).toList());
        List<GsSettlementItemVo> rows = new ArrayList<>(records.size());
        for (GsSettlementItem i : records) {
            GsSettlementItemVo vo = new GsSettlementItemVo();
            vo.setItemId(i.getItemId());
            vo.setTaskId(i.getTaskId());
            vo.setVisitorId(i.getVisitorId());
            GsVisitor v = visitors.get(i.getVisitorId());
            if (v != null) {
                vo.setVisitorName(v.getRealName());
                vo.setMobile(StrUtil.isBlank(v.getMobile()) ? null : DesensitizedUtil.mobilePhone(v.getMobile()));
            }
            GsTask t = tasks.get(i.getTaskId());
            if (t != null) {
                vo.setStoreCode(t.getStoreCode());
                vo.setStoreName(t.getStoreName());
            }
            vo.setRoundId(i.getRoundId());
            GsRound r = rounds.get(i.getRoundId());
            vo.setRoundName(r == null ? null : r.getRoundName());
            vo.setAmount(i.getAmount());
            vo.setKind(i.getKind());
            vo.setStatus(i.getStatus());
            vo.setBatchId(i.getBatchId());
            GsSettlementBatch b = batches.get(i.getBatchId());
            vo.setBatchNo(b == null ? null : b.getBatchNo());
            vo.setExportedTime(i.getExportedTime());
            vo.setReason(i.getReason());
            vo.setCreateTime(i.getCreateTime());
            rows.add(vo);
        }
        TableDataInfo<GsSettlementItemVo> info = TableDataInfo.build(rows);
        info.setTotal(page.getTotal());
        return info;
    }

    /** 待结算条目的条数、访问员数与金额，生成工资表前给用户确认 */
    public GsSettlementPendingVo pending(Long roundId) {
        String tenantId = GsTenantGuard.requireBrandTenant();
        Map<String, Object> m = itemMapper.pendingSummary(tenantId, roundId);
        GsSettlementPendingVo vo = new GsSettlementPendingVo();
        vo.setItemCount(m == null ? 0 : ((Number) m.get("item_count")).intValue());
        vo.setVisitorCount(m == null ? 0 : ((Number) m.get("visitor_count")).intValue());
        vo.setTotalAmount(m == null ? BigDecimal.ZERO.setScale(2) : ((BigDecimal) m.get("total_amount")).setScale(2));
        return vo;
    }

    // ---------------------------------------------------------------- 补偿

    /** 结算筛选仅列本品牌已有条目的轮次。 */
    public TableDataInfo<GsRoundOptionVo> itemRoundOptions(String keyword, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        return roundOptions(keyword, pageQuery, "select 1 from gs_settlement_item i"
            + " where i.tenant_id = gs_round.tenant_id and i.round_id = gs_round.round_id");
    }

    /** 结算筛选仅列本品牌已有条目的访问员，可随选中的轮次收窄。 */
    public TableDataInfo<GsSettlementVisitorOptionVo> itemVisitorOptions(Long roundId, String keyword, PageQuery pageQuery) {
        String tenant = GsTenantGuard.requireBrandTenant();
        LambdaQueryWrapper<GsVisitor> query = visitorOptionsQuery(keyword);
        String scope = "select 1 from gs_settlement_item i where i.tenant_id = {0} and i.visitor_id = gs_visitor.visitor_id";
        if (roundId == null) {
            query.exists(scope, tenant);
        } else {
            query.exists(scope + " and i.round_id = {1}", tenant, roundId);
        }
        return visitorOptions(query, pageQuery);
    }

    /** 补偿轮次含仍有承接人或留有任务款、答卷的任务。 */
    public TableDataInfo<GsRoundOptionVo> compensationRoundOptions(String keyword, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        return roundOptions(keyword, pageQuery, "select 1 from gs_task t"
            + " where t.tenant_id = gs_round.tenant_id and t.round_id = gs_round.round_id and " + taskHasUndertaker("t"));
    }

    /** 在本品牌和所选轮次中按店码或店名查可补偿任务。 */
    public TableDataInfo<GsCompensationTaskOptionVo> compensationTaskOptions(Long roundId, String keyword, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        String search = StrUtil.trim(keyword);
        Page<GsTask> page = taskMapper.selectPage(optionPage(pageQuery), new LambdaQueryWrapper<GsTask>()
            .select(GsTask::getTaskId, GsTask::getStoreCode, GsTask::getStoreName, GsTask::getVisitorId)
            .eq(GsTask::getRoundId, roundId)
            .apply(taskHasUndertaker("gs_task"))
            .and(StrUtil.isNotBlank(search), w -> w.like(GsTask::getStoreCode, search).or().like(GsTask::getStoreName, search))
            .orderByAsc(GsTask::getStoreCode, GsTask::getTaskId));
        Map<Long, GsVisitor> currentVisitors = visitorsOf(page.getRecords().stream().map(GsTask::getVisitorId).toList());
        return new TableDataInfo<>(page.getRecords().stream()
            .map(t -> new GsCompensationTaskOptionVo(t.getTaskId(), t.getStoreCode(), t.getStoreName(), t.getVisitorId(),
                visitorName(t.getVisitorId() == null ? null : currentVisitors.get(t.getVisitorId()))))
            .toList(), page.getTotal());
    }

    /** 补偿选人和保存使用同一承接证据。 */
    public TableDataInfo<GsSettlementVisitorOptionVo> compensationVisitorOptions(Long taskId, String keyword, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        Set<Long> undertakers = undertakerIds(requireCompensationTask(taskId));
        if (undertakers.isEmpty()) {
            return new TableDataInfo<>(List.of(), 0);
        }
        return visitorOptions(visitorOptionsQuery(keyword).in(GsVisitor::getVisitorId, undertakers), pageQuery);
    }

    private TableDataInfo<GsRoundOptionVo> roundOptions(String keyword, PageQuery pageQuery, String scope) {
        String search = StrUtil.trim(keyword);
        Page<GsRound> page = roundMapper.selectPage(optionPage(pageQuery), new LambdaQueryWrapper<GsRound>()
            .select(GsRound::getRoundId, GsRound::getRoundName)
            .exists(scope)
            .like(StrUtil.isNotBlank(search), GsRound::getRoundName, search)
            .orderByDesc(GsRound::getRoundId));
        return new TableDataInfo<>(page.getRecords().stream()
            .map(r -> new GsRoundOptionVo(r.getRoundId(), r.getRoundName())).toList(), page.getTotal());
    }

    private TableDataInfo<GsSettlementVisitorOptionVo> visitorOptions(LambdaQueryWrapper<GsVisitor> query, PageQuery pageQuery) {
        Page<GsVisitor> page = visitorMapper.selectPage(optionPage(pageQuery), query);
        return new TableDataInfo<>(page.getRecords().stream()
            .map(v -> new GsSettlementVisitorOptionVo(v.getVisitorId(), visitorName(v)))
            .toList(), page.getTotal());
    }

    private static String visitorName(GsVisitor v) {
        return v == null ? null : StrUtil.blankToDefault(v.getRealName(), v.getNickName());
    }

    private static LambdaQueryWrapper<GsVisitor> visitorOptionsQuery(String keyword) {
        String search = StrUtil.trim(keyword);
        return new LambdaQueryWrapper<GsVisitor>()
            .select(GsVisitor::getVisitorId, GsVisitor::getRealName, GsVisitor::getNickName)
            .and(StrUtil.isNotBlank(search), w -> w.like(GsVisitor::getRealName, search).or().like(GsVisitor::getNickName, search))
            .orderByAsc(GsVisitor::getVisitorId);
    }

    private static <T> Page<T> optionPage(PageQuery pageQuery) {
        long number = pageQuery.getPageNum() == null ? 1 : Math.max(1, pageQuery.getPageNum());
        long size = pageQuery.getPageSize() == null ? 30 : Math.max(1, Math.min(100, pageQuery.getPageSize()));
        return new Page<>(number, size);
    }

    /** 判断任务是否有承接证据，供轮次和任务候选的分页查询使用。 */
    private static String taskHasUndertaker(String taskAlias) {
        return "(" + taskAlias + ".visitor_id is not null"
            + " or exists (select 1 from gs_settlement_item i where i.tenant_id = " + taskAlias
            + ".tenant_id and i.task_id = " + taskAlias + ".task_id and i.kind = '" + GsSettlementRules.KIND_TASK + "')"
            + " or exists (select 1 from gs_answer_sheet s where s.tenant_id = " + taskAlias
            + ".tenant_id and s.task_id = " + taskAlias + ".task_id))";
    }

    private GsTask requireCompensationTask(Long taskId) {
        GsTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("任务不存在");
        }
        return task;
    }

    private Set<Long> undertakerIds(GsTask task) {
        List<Long> taskOwners = itemMapper.selectList(new LambdaQueryWrapper<GsSettlementItem>()
                .select(GsSettlementItem::getVisitorId)
                .eq(GsSettlementItem::getTaskId, task.getTaskId())
                .eq(GsSettlementItem::getKind, GsSettlementRules.KIND_TASK))
            .stream().map(GsSettlementItem::getVisitorId).toList();
        List<Long> sheetOwners = sheetMapper.selectList(new LambdaQueryWrapper<GsAnswerSheet>()
                .select(GsAnswerSheet::getVisitorId)
                .eq(GsAnswerSheet::getTaskId, task.getTaskId()))
            .stream().map(GsAnswerSheet::getVisitorId).toList();
        return GsSettlementRules.undertakers(task.getVisitorId(), taskOwners, sheetOwners);
    }

    /**
     * 新增手工补偿：任务属于当前租户，访问员承接过该任务（当前承接人、有该任务的任务结算条目、
     * 或在该任务上有答卷——到店后被撤回或任务取消的情形）；写审计
     */
    @Transactional(rollbackFor = Exception.class)
    public GsSettlementItemVo addCompensation(GsCompensationBo bo) {
        String tenantId = GsTenantGuard.requireBrandTenant();
        BigDecimal amount = GsSettlementRules.checkCompensationAmount(bo.getAmount());
        String reason = GsSettlementRules.checkReason(bo.getReason());
        GsTask task = requireCompensationTask(bo.getTaskId());
        if (visitorMapper.selectById(bo.getVisitorId()) == null) {
            throw new ServiceException("访问员不存在");
        }
        if (!undertakerIds(task).contains(bo.getVisitorId())) {
            throw new ServiceException("该访问员没有承接过这个任务，不能补偿");
        }
        GsSettlementItem item = new GsSettlementItem();
        item.setTenantId(tenantId);
        item.setTaskId(task.getTaskId());
        item.setVisitorId(bo.getVisitorId());
        item.setRoundId(task.getRoundId());
        item.setAmount(amount);
        item.setStatus(GsSettlementRules.STATUS_PENDING);
        item.setKind(GsSettlementRules.KIND_COMPENSATION);
        item.setReason(reason);
        itemMapper.insert(item);
        auditLogService.record(GsAuditLogService.BIZ_SETTLEMENT, item.getItemId(), "compensation_add", null,
            Map.of("taskId", task.getTaskId(), "visitorId", bo.getVisitorId(), "amount", amount), reason);
        GsSettlementItemVo vo = new GsSettlementItemVo();
        vo.setItemId(item.getItemId());
        vo.setTaskId(item.getTaskId());
        vo.setVisitorId(item.getVisitorId());
        vo.setAmount(amount);
        vo.setKind(item.getKind());
        vo.setStatus(item.getStatus());
        vo.setReason(reason);
        return vo;
    }

    /** 删除补偿：只能删待结算的补偿条目；写审计 */
    @Transactional(rollbackFor = Exception.class)
    public void removeCompensation(Long itemId) {
        GsTenantGuard.requireBrandTenant();
        GsSettlementItem item = itemId == null ? null : itemMapper.selectById(itemId);
        if (item == null) {
            throw new ServiceException("结算条目不存在");
        }
        if (!GsSettlementRules.KIND_COMPENSATION.equals(item.getKind())) {
            throw new ServiceException("只能删除补偿条目");
        }
        if (!GsSettlementRules.STATUS_PENDING.equals(item.getStatus())) {
            throw new ServiceException("已出表的补偿不能删除");
        }
        int rows = itemMapper.delete(new LambdaQueryWrapper<GsSettlementItem>()
            .eq(GsSettlementItem::getItemId, itemId)
            .eq(GsSettlementItem::getKind, GsSettlementRules.KIND_COMPENSATION)
            .eq(GsSettlementItem::getStatus, GsSettlementRules.STATUS_PENDING));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        auditLogService.record(GsAuditLogService.BIZ_SETTLEMENT, itemId, "compensation_remove",
            Map.of("taskId", item.getTaskId(), "visitorId", item.getVisitorId(), "amount", item.getAmount()), null,
            item.getReason());
    }

    // ---------------------------------------------------------------- 批次

    /**
     * 生成工资表批次。同一租户的生成被咨询锁串行化；先插入批次行取得编号，再用带 {@code status = 'pending'}
     * 条件的批量更新把条目转为已出表，按实际更新的条目回填汇总。没有待结算条目时抛错并整体回滚
     */
    @Transactional(rollbackFor = Exception.class)
    public GsSettlementBatchVo generate(GsBatchBo bo) {
        String tenantId = GsTenantGuard.requireBrandTenant();
        Long roundId = bo.getRoundId();
        GsRound round = null;
        if (roundId != null) {
            round = roundMapper.selectById(roundId);
            if (round == null) {
                throw new ServiceException("轮次不存在");
            }
        }
        String remark = GsAppealRules.optionalText(bo.getRemark(), "备注", GsSettlementRules.MAX_REASON);
        batchMapper.lock("gs_settlement_batch:" + tenantId);
        Date now = new Date();
        LocalDate today = LocalDate.now();
        String lastNo = batchMapper.lastBatchNo(tenantId, GsSettlementRules.batchPrefix(today));
        GsSettlementBatch batch = new GsSettlementBatch();
        batch.setTenantId(tenantId);
        batch.setBatchNo(GsSettlementRules.batchNo(today, GsSettlementRules.nextSeq(lastNo, today)));
        batch.setRoundId(roundId);
        batch.setItemCount(0);
        batch.setVisitorCount(0);
        batch.setTotalAmount(BigDecimal.ZERO.setScale(2));
        batch.setRemark(remark);
        batchMapper.insert(batch);
        int rows = itemMapper.markExported(tenantId, roundId, batch.getBatchId(), now);
        if (rows == 0) {
            throw new ServiceException(GsSettlementRules.NO_PENDING);
        }
        List<GsSettlementItem> items = itemMapper.selectList(new LambdaQueryWrapper<GsSettlementItem>()
            .eq(GsSettlementItem::getBatchId, batch.getBatchId()));
        GsSettlementRules.Summary summary = GsSettlementRules.summarize(items.stream()
            .map(i -> new GsSettlementRules.Line(i.getVisitorId(), i.getKind(), i.getAmount())).toList());
        batch.setItemCount(summary.itemCount());
        batch.setVisitorCount(summary.visitorCount());
        batch.setTotalAmount(summary.totalAmount());
        batchMapper.update(null, new LambdaUpdateWrapper<GsSettlementBatch>()
            .eq(GsSettlementBatch::getBatchId, batch.getBatchId())
            .set(GsSettlementBatch::getItemCount, summary.itemCount())
            .set(GsSettlementBatch::getVisitorCount, summary.visitorCount())
            .set(GsSettlementBatch::getTotalAmount, summary.totalAmount()));
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("batchNo", batch.getBatchNo());
        after.put("roundId", roundId);
        after.put("itemCount", summary.itemCount());
        after.put("visitorCount", summary.visitorCount());
        after.put("totalAmount", summary.totalAmount());
        auditLogService.record(GsAuditLogService.BIZ_SETTLEMENT, batch.getBatchId(), "batch_generate", null, after, remark);
        return toBatchVo(batch, round == null ? null : round.getRoundName());
    }

    /** 批次分页 */
    public TableDataInfo<GsSettlementBatchVo> batches(GsBatchQueryBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        // 筛选精度为秒，用下一秒作排他上限，覆盖截止秒内带小数的生成时间。
        Date endExclusive = bo.getEndTime() == null ? null : Date.from(bo.getEndTime().toInstant().plusSeconds(1));
        Page<GsSettlementBatch> page = batchMapper.selectPage(pageQuery.build(), new LambdaQueryWrapper<GsSettlementBatch>()
            .like(StrUtil.isNotBlank(bo.getBatchNo()), GsSettlementBatch::getBatchNo, StrUtil.trim(bo.getBatchNo()))
            .eq(bo.getRoundId() != null, GsSettlementBatch::getRoundId, bo.getRoundId())
            .ge(bo.getBeginTime() != null, GsSettlementBatch::getCreateTime, bo.getBeginTime())
            .lt(endExclusive != null, GsSettlementBatch::getCreateTime, endExclusive)
            .orderByDesc(GsSettlementBatch::getBatchId));
        Map<Long, GsRound> rounds = roundsOf(page.getRecords().stream().map(GsSettlementBatch::getRoundId).toList());
        List<GsSettlementBatchVo> rows = new ArrayList<>();
        for (GsSettlementBatch b : page.getRecords()) {
            GsRound r = rounds.get(b.getRoundId());
            rows.add(toBatchVo(b, r == null ? null : r.getRoundName()));
        }
        TableDataInfo<GsSettlementBatchVo> info = TableDataInfo.build(rows);
        info.setTotal(page.getTotal());
        return info;
    }

    /** 批次详情：含按访问员汇总的列表，手机号打码 */
    public GsSettlementBatchDetailVo batchDetail(Long batchId) {
        GsTenantGuard.requireBrandTenant();
        GsSettlementBatch batch = requireBatch(batchId);
        GsRound round = batch.getRoundId() == null ? null : roundMapper.selectById(batch.getRoundId());
        GsSettlementBatchVo base = toBatchVo(batch, round == null ? null : round.getRoundName());
        GsSettlementBatchDetailVo vo = new GsSettlementBatchDetailVo();
        vo.setBatchId(base.getBatchId());
        vo.setBatchNo(base.getBatchNo());
        vo.setRoundId(base.getRoundId());
        vo.setRoundName(base.getRoundName());
        vo.setItemCount(base.getItemCount());
        vo.setVisitorCount(base.getVisitorCount());
        vo.setTotalAmount(base.getTotalAmount());
        vo.setRemark(base.getRemark());
        vo.setCreateBy(base.getCreateBy());
        vo.setCreateTime(base.getCreateTime());
        GsSettlementRules.Summary summary = summaryOf(batchId);
        Map<Long, GsVisitor> visitors = visitorsOf(summary.visitors().stream().map(GsSettlementRules.VisitorTotal::visitorId).toList());
        for (GsSettlementRules.VisitorTotal t : summary.visitors()) {
            GsSettlementBatchDetailVo.VisitorRow row = new GsSettlementBatchDetailVo.VisitorRow();
            row.setVisitorId(t.visitorId());
            GsVisitor v = visitors.get(t.visitorId());
            if (v != null) {
                row.setVisitorName(v.getRealName());
                row.setMobile(StrUtil.isBlank(v.getMobile()) ? null : DesensitizedUtil.mobilePhone(v.getMobile()));
            }
            row.setItemCount(t.itemCount());
            row.setTaskAmount(t.taskAmount());
            row.setCompensationAmount(t.compensationAmount());
            row.setTotal(t.total());
            vo.getVisitors().add(row);
        }
        return vo;
    }

    /**
     * 批次导出数据：汇总与明细都只由条目的批次编号决定，重复下载内容相同。手机号为完整号码，不含身份证号。
     * 写一条“导出”审计
     */
    @Transactional(rollbackFor = Exception.class)
    public GsSettlementExportData exportData(Long batchId) {
        GsTenantGuard.requireBrandTenant();
        GsSettlementBatch batch = requireBatch(batchId);
        List<GsSettlementItem> items = itemsOf(batchId);
        GsSettlementRules.Summary summary = GsSettlementRules.summarize(items.stream()
            .map(i -> new GsSettlementRules.Line(i.getVisitorId(), i.getKind(), i.getAmount())).toList());
        Map<Long, GsVisitor> visitors = visitorsOf(items.stream().map(GsSettlementItem::getVisitorId).toList());
        Map<Long, GsTask> tasks = tasksOf(items.stream().map(GsSettlementItem::getTaskId).toList());
        Map<Long, GsRound> rounds = roundsOf(items.stream().map(GsSettlementItem::getRoundId).toList());
        List<GsSettlementSummaryExportVo> summaryRows = new ArrayList<>();
        for (GsSettlementRules.VisitorTotal t : summary.visitors()) {
            GsVisitor v = visitors.get(t.visitorId());
            GsSettlementSummaryExportVo row = new GsSettlementSummaryExportVo();
            row.setVisitorId(String.valueOf(t.visitorId()));
            row.setRealName(v == null ? null : v.getRealName());
            row.setMobile(v == null ? null : v.getMobile());
            row.setItemCount(t.itemCount());
            row.setTaskAmount(t.taskAmount());
            row.setCompensationAmount(t.compensationAmount());
            row.setTotal(t.total());
            summaryRows.add(row);
        }
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        List<GsSettlementDetailExportVo> details = new ArrayList<>();
        for (GsSettlementItem i : items) {
            GsVisitor v = visitors.get(i.getVisitorId());
            GsTask t = tasks.get(i.getTaskId());
            GsRound r = rounds.get(i.getRoundId());
            GsSettlementDetailExportVo row = new GsSettlementDetailExportVo();
            row.setVisitorId(String.valueOf(i.getVisitorId()));
            row.setRealName(v == null ? null : v.getRealName());
            row.setStoreCode(t == null ? null : t.getStoreCode());
            row.setStoreName(t == null ? null : t.getStoreName());
            row.setRoundName(r == null ? null : r.getRoundName());
            row.setKind(GsSettlementRules.KIND_COMPENSATION.equals(i.getKind()) ? "手工补偿" : "任务结算");
            row.setAmount(i.getAmount() == null ? null : i.getAmount().setScale(2));
            row.setReason(i.getReason());
            row.setReleasedTime(t == null || t.getReleasedTime() == null ? null : fmt.format(t.getReleasedTime()));
            details.add(row);
        }
        auditLogService.record(GsAuditLogService.BIZ_SETTLEMENT, batchId, "batch_export", null,
            Map.of("batchNo", batch.getBatchNo(), "itemCount", items.size()), null);
        return new GsSettlementExportData(batch.getBatchNo(), summaryRows, details);
    }

    // ---------------------------------------------------------------- 内部

    private GsSettlementBatch requireBatch(Long batchId) {
        GsSettlementBatch batch = batchId == null ? null : batchMapper.selectById(batchId);
        if (batch == null) {
            throw new ServiceException("批次不存在");
        }
        return batch;
    }

    /** 批次内的条目，顺序固定（访问员、条目编号），保证重复导出内容一致 */
    private List<GsSettlementItem> itemsOf(Long batchId) {
        return itemMapper.selectList(new LambdaQueryWrapper<GsSettlementItem>()
            .eq(GsSettlementItem::getBatchId, batchId)
            .orderByAsc(GsSettlementItem::getVisitorId).orderByAsc(GsSettlementItem::getItemId));
    }

    private GsSettlementRules.Summary summaryOf(Long batchId) {
        return GsSettlementRules.summarize(itemsOf(batchId).stream()
            .map(i -> new GsSettlementRules.Line(i.getVisitorId(), i.getKind(), i.getAmount())).toList());
    }

    private static GsSettlementBatchVo toBatchVo(GsSettlementBatch b, String roundName) {
        GsSettlementBatchVo vo = new GsSettlementBatchVo();
        vo.setBatchId(b.getBatchId());
        vo.setBatchNo(b.getBatchNo());
        vo.setRoundId(b.getRoundId());
        vo.setRoundName(roundName);
        vo.setItemCount(b.getItemCount());
        vo.setVisitorCount(b.getVisitorCount());
        vo.setTotalAmount(b.getTotalAmount());
        vo.setRemark(b.getRemark());
        vo.setCreateBy(b.getCreateBy());
        vo.setCreateTime(b.getCreateTime());
        return vo;
    }

    /** 访问员姓名与手机号（平台级表，不过租户过滤）。只取需要的列，不读身份证号 */
    private Map<Long, GsVisitor> visitorsOf(Collection<Long> ids) {
        Set<Long> set = ids.stream().filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, GsVisitor> map = new HashMap<>();
        for (List<Long> part : CollUtil.split(set, 500)) {
            for (GsVisitor v : visitorMapper.selectList(new LambdaQueryWrapper<GsVisitor>()
                .select(GsVisitor::getVisitorId, GsVisitor::getRealName, GsVisitor::getMobile)
                .in(GsVisitor::getVisitorId, part))) {
                map.put(v.getVisitorId(), v);
            }
        }
        return map;
    }

    private Map<Long, GsTask> tasksOf(Collection<Long> ids) {
        Set<Long> set = ids.stream().filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, GsTask> map = new HashMap<>();
        for (List<Long> part : CollUtil.split(set, 500)) {
            for (GsTask t : taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
                .select(GsTask::getTaskId, GsTask::getStoreCode, GsTask::getStoreName, GsTask::getReleasedTime)
                .in(GsTask::getTaskId, part))) {
                map.put(t.getTaskId(), t);
            }
        }
        return map;
    }

    private Map<Long, GsRound> roundsOf(Collection<Long> ids) {
        Set<Long> set = ids.stream().filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        if (set.isEmpty()) {
            return new HashMap<>();
        }
        return roundMapper.selectList(new LambdaQueryWrapper<GsRound>()
                .select(GsRound::getRoundId, GsRound::getRoundName).in(GsRound::getRoundId, set))
            .stream().collect(Collectors.toMap(GsRound::getRoundId, Function.identity()));
    }

    private Map<Long, GsSettlementBatch> batchesOf(Collection<Long> ids) {
        Set<Long> set = ids.stream().filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        if (set.isEmpty()) {
            return new HashMap<>();
        }
        return batchMapper.selectList(new LambdaQueryWrapper<GsSettlementBatch>()
                .select(GsSettlementBatch::getBatchId, GsSettlementBatch::getBatchNo).in(GsSettlementBatch::getBatchId, set))
            .stream().collect(Collectors.toMap(GsSettlementBatch::getBatchId, Function.identity()));
    }
}
