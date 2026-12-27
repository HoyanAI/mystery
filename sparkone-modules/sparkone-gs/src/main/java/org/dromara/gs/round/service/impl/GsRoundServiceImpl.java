package org.dromara.gs.round.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.idev.excel.FastExcel;
import cn.idev.excel.exception.ExcelAnalysisException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.appeal.GsAppealRules;
import org.dromara.gs.appeal.GsAppealStatus;
import org.dromara.gs.appeal.domain.GsAppeal;
import org.dromara.gs.appeal.mapper.GsAppealMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.config.domain.vo.GsConfigVo;
import org.dromara.gs.config.service.IGsConfigService;
import org.dromara.gs.exam.domain.vo.GsExamOptionVo;
import org.dromara.gs.exam.service.GsRoundExamService;
import org.dromara.gs.questionnaire.domain.GsProject;
import org.dromara.gs.questionnaire.domain.GsQuestionnaire;
import org.dromara.gs.questionnaire.domain.GsQuestionnaireVersion;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.mapper.GsProjectMapper;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireMapper;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireVersionMapper;
import org.dromara.gs.round.GsRoundFinishRules;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.domain.GsRoundStore;
import org.dromara.gs.round.domain.bo.GsRoundBo;
import org.dromara.gs.round.domain.bo.GsRoundStoreItemBo;
import org.dromara.gs.round.domain.bo.GsRoundStoresBo;
import org.dromara.gs.round.domain.vo.GsRoundImportVo;
import org.dromara.gs.round.domain.vo.GsRoundPublishVo;
import org.dromara.gs.round.domain.vo.GsRoundStoreVo;
import org.dromara.gs.round.domain.vo.GsRoundVo;
import org.dromara.gs.round.importer.GsRoundStoreImportListener;
import org.dromara.gs.round.importer.GsRoundStoreImportVo;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.round.mapper.GsRoundStoreMapper;
import org.dromara.gs.round.service.IGsRoundService;
import org.dromara.gs.round.service.GsRoundStateMachine;
import org.dromara.gs.store.domain.GsStore;
import org.dromara.gs.store.domain.GsStoreFilters;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.dromara.gs.store.domain.vo.GsStoreVo;
import org.dromara.gs.store.mapper.GsStoreMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 轮次服务。轮次、名单、任务都是租户级表，这里不写 tenant_id 条件
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsRoundServiceImpl implements IGsRoundService {

    private static final String MODE_REPLACE = "replace";
    private static final String MODE_APPEND = "append";
    private static final String STALE = "状态已变化，请刷新";

    private final GsRoundMapper baseMapper;
    private final GsRoundStoreMapper roundStoreMapper;
    private final GsTaskMapper taskMapper;
    private final GsStoreMapper storeMapper;
    private final GsProjectMapper projectMapper;
    private final GsQuestionnaireMapper questionnaireMapper;
    private final GsQuestionnaireVersionMapper versionMapper;
    private final IGsConfigService configService;
    private final GsAuditLogService auditLogService;
    private final GsAppealMapper appealMapper;
    private final GsRoundExamService roundExamService;

    @Override
    public TableDataInfo<GsRoundVo> selectPage(GsRoundBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        LambdaQueryWrapper<GsRound> lqw = new LambdaQueryWrapper<GsRound>()
            .eq(bo.getProjectId() != null, GsRound::getProjectId, bo.getProjectId())
            .like(StrUtil.isNotBlank(bo.getRoundName()), GsRound::getRoundName, bo.getRoundName())
            .eq(StrUtil.isNotBlank(bo.getStatus()), GsRound::getStatus, bo.getStatus())
            .orderByDesc(GsRound::getRoundId);
        Page<GsRound> page = baseMapper.selectPage(pageQuery.build(), lqw);
        TableDataInfo<GsRoundVo> info = TableDataInfo.build(toVos(page.getRecords()));
        info.setTotal(page.getTotal());
        return info;
    }

    @Override
    public GsRoundVo selectById(Long roundId) {
        GsTenantGuard.requireBrandTenant();
        return toVos(List.of(requireRound(roundId))).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long insert(GsRoundBo bo) {
        GsTenantGuard.requireBrandTenant();
        checkDates(bo);
        checkVersion(bo.getProjectId(), bo.getVersionId());
        roundExamService.requireUsable(bo.getProjectId(), examVersionOf(bo));
        GsRound round = new GsRound();
        fill(round, bo);
        round.setRoundId(null);
        round.setStatus(GsRoundStatus.DRAFT);
        baseMapper.insert(round);
        auditLogService.record(GsAuditLogService.BIZ_ROUND, round.getRoundId(), "create", null,
            Map.of("status", GsRoundStatus.DRAFT, "roundName", round.getRoundName()), null);
        return round.getRoundId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(GsRoundBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = requireRound(bo.getRoundId());
        requireStatus(round, GsRoundStatus.DRAFT, "只有草稿轮次可以修改");
        checkDates(bo);
        checkVersion(bo.getProjectId(), bo.getVersionId());
        roundExamService.requireUsable(bo.getProjectId(), examVersionOf(bo));
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsRound>()
            .eq(GsRound::getRoundId, round.getRoundId())
            .eq(GsRound::getStatus, GsRoundStatus.DRAFT)
            .set(GsRound::getProjectId, bo.getProjectId())
            .set(GsRound::getRoundName, bo.getRoundName().trim())
            .set(GsRound::getVersionId, bo.getVersionId())
            .set(GsRound::getStartDate, bo.getStartDate())
            .set(GsRound::getEndDate, bo.getEndDate())
            .set(GsRound::getAdmissionRequired, Boolean.TRUE.equals(bo.getAdmissionRequired()))
            .set(GsRound::getExamVersionId, examVersionOf(bo)));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long roundId) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = requireRound(roundId);
        requireStatus(round, GsRoundStatus.DRAFT, "只有草稿轮次可以删除");
        // 条件删除（逻辑删除）：并发发布时只有一个成功
        int rows = baseMapper.delete(new LambdaQueryWrapper<GsRound>()
            .eq(GsRound::getRoundId, roundId).eq(GsRound::getStatus, GsRoundStatus.DRAFT));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        roundStoreMapper.delete(new LambdaQueryWrapper<GsRoundStore>().eq(GsRoundStore::getRoundId, roundId));
        auditLogService.record(GsAuditLogService.BIZ_ROUND, roundId, "delete",
            Map.of("status", GsRoundStatus.DRAFT, "roundName", round.getRoundName()), null, null);
    }

    @Override
    public List<GsRoundStoreVo> listStores(Long roundId) {
        GsTenantGuard.requireBrandTenant();
        requireRound(roundId);
        List<GsRoundStore> rows = roundStoreMapper.selectList(new LambdaQueryWrapper<GsRoundStore>()
            .eq(GsRoundStore::getRoundId, roundId).orderByAsc(GsRoundStore::getId));
        Map<Long, GsStore> stores = loadStores(rows.stream().map(GsRoundStore::getStoreId).collect(Collectors.toSet()));
        List<GsRoundStoreVo> list = new ArrayList<>(rows.size());
        for (GsRoundStore r : rows) {
            GsRoundStoreVo vo = new GsRoundStoreVo();
            vo.setId(r.getId());
            vo.setStoreId(r.getStoreId());
            vo.setBasePrice(r.getBasePrice());
            GsStore s = stores.get(r.getStoreId());
            if (s != null) {
                vo.setStoreCode(s.getStoreCode());
                vo.setStoreName(s.getStoreName());
                vo.setCity(s.getCity());
                vo.setRegion(s.getRegion());
            }
            list.add(vo);
        }
        list.sort(java.util.Comparator.comparing(GsRoundStoreVo::getStoreCode, java.util.Comparator.nullsLast(String::compareTo)));
        return list;
    }

    @Override
    public TableDataInfo<GsStoreVo> listStoreCandidates(Long roundId, GsStoreBo filters, PageQuery pageQuery, boolean all) {
        GsTenantGuard.requireBrandTenant();
        requireStoreAddable(requireRound(roundId));
        LambdaQueryWrapper<GsStore> query = GsStoreFilters.matching(filters)
            .select(GsStore::getStoreId, GsStore::getStoreCode, GsStore::getStoreName, GsStore::getCity,
                GsStore::getRegion, GsStore::getSubRegion)
            .eq(GsStore::getStatus, "0")
            .apply("store_id NOT IN (SELECT store_id FROM gs_round_store WHERE round_id = {0})", roundId);
        Page<GsStore> page = all
            ? new Page<>(1, GsRoundStoresBo.MAX_ITEMS + 1L, false)
            : new Page<>(pageQuery.getPageNum() == null ? 1 : Math.max(1, pageQuery.getPageNum()),
                pageQuery.getPageSize() == null ? 10 : Math.clamp(pageQuery.getPageSize(), 1, 100));
        Page<GsStoreVo> result = storeMapper.selectVoPage(page, query);
        if (all && result.getRecords().size() > GsRoundStoresBo.MAX_ITEMS) {
            throw new ServiceException("筛选结果超过 5000 家，请缩小筛选范围后再全选");
        }
        return all ? TableDataInfo.build(result.getRecords()) : TableDataInfo.build(result);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addStores(Long roundId, GsRoundStoresBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = requireRound(roundId);
        requireStoreAddable(round);
        if (bo.getExpectedRoundStatus() != null && !bo.getExpectedRoundStatus().equals(round.getStatus())) {
            throw new ServiceException(STALE);
        }
        // 先锁轮次行：与发布、完结、收尾、导入、删名单互斥，之后轮次状态不会再变
        lockRound(round);
        Map<Long, BigDecimal> items = storePricesById(bo);
        Map<Long, GsStore> stores = loadStores(items.keySet());
        for (Long storeId : items.keySet()) {
            GsStore s = stores.get(storeId);
            if (s == null) {
                throw new ServiceException("门店不存在");
            }
            if (!"0".equals(s.getStatus())) {
                throw new ServiceException("门店 " + s.getStoreCode() + " 已停用，不能加入名单");
            }
        }
        Set<Long> exist = roundStoreMapper.selectList(new LambdaQueryWrapper<GsRoundStore>()
            .eq(GsRoundStore::getRoundId, roundId).in(GsRoundStore::getStoreId, items.keySet()))
            .stream().map(GsRoundStore::getStoreId).collect(Collectors.toSet());
        if (!exist.isEmpty()) {
            String codes = exist.stream().map(id -> stores.get(id).getStoreCode()).sorted().collect(Collectors.joining("、"));
            throw new ServiceException("同一轮同一门店不能重复，已在名单中：" + codes);
        }
        List<GsRoundStore> rows = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> e : items.entrySet()) {
            GsRoundStore rs = new GsRoundStore();
            rs.setRoundId(roundId);
            rs.setStoreId(e.getKey());
            rs.setBasePrice(e.getValue());
            rows.add(rs);
        }
        try {
            roundStoreMapper.insertBatch(rows);
            if (GsRoundStatus.RUNNING.equals(round.getStatus())) {
                // 执行中增补：轮次行已锁定且仍是执行中，直接生成任务
                List<GsTask> tasks = rows.stream()
                    .map(r -> buildTask(round, stores.get(r.getStoreId()), r.getBasePrice())).toList();
                taskMapper.insertBatch(tasks, 500);
                auditLogService.recordAll(GsAuditLogService.BIZ_TASK, tasks.stream().map(GsTask::getTaskId).toList(),
                    "create", null, Map.of("status", GsTaskStatus.UNASSIGNED, "roundId", roundId), "执行中增补门店");
            }
        } catch (DuplicateKeyException e) {
            throw new ServiceException("同一轮同一门店不能重复，请刷新后重试");
        }
        auditLogService.record(GsAuditLogService.BIZ_ROUND, roundId, "add_stores", null,
            Map.of("count", rows.size(), "roundStatus", round.getStatus()), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStorePrices(Long roundId, GsRoundStoresBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = requireRound(roundId);
        requireStatus(round, GsRoundStatus.DRAFT, "只有草稿轮次可以修改基准价");
        lockRound(round);
        Map<Long, BigDecimal> prices = storePricesById(bo);
        List<GsRoundStore> stores = roundStoreMapper.selectList(new LambdaQueryWrapper<GsRoundStore>()
            .eq(GsRoundStore::getRoundId, roundId).in(GsRoundStore::getStoreId, prices.keySet()));
        if (stores.size() != prices.size()) {
            throw new ServiceException("所选门店不都在本轮名单中，请刷新后重试");
        }
        Map<Long, BigDecimal> before = new LinkedHashMap<>();
        for (GsRoundStore row : stores) {
            before.put(row.getStoreId(), row.getBasePrice());
            row.setBasePrice(prices.get(row.getStoreId()));
        }
        roundStoreMapper.updateBatchById(stores, 500);
        auditLogService.record(GsAuditLogService.BIZ_ROUND, roundId, "update_store_prices",
            Map.of("prices", before), Map.of("prices", prices), null);
    }

    private static Map<Long, BigDecimal> storePricesById(GsRoundStoresBo bo) {
        Map<Long, BigDecimal> prices = new LinkedHashMap<>();
        for (GsRoundStoreItemBo item : bo.getItems()) {
            if (prices.put(item.getStoreId(), item.getBasePrice().setScale(2)) != null) {
                throw new ServiceException("所选门店有重复");
            }
        }
        return prices;
    }

    private static void requireStoreAddable(GsRound round) {
        if (!GsRoundStatus.DRAFT.equals(round.getStatus()) && !GsRoundStatus.RUNNING.equals(round.getStatus())) {
            throw new ServiceException("只有草稿或执行中的轮次可以加入门店");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteStores(Long roundId, Collection<Long> ids) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = requireRound(roundId);
        requireStatus(round, GsRoundStatus.DRAFT, "只有草稿轮次可以从名单删除门店");
        lockRound(round);
        if (CollUtil.isEmpty(ids)) {
            throw new ServiceException("请选择要删除的名单行");
        }
        Set<Long> idSet = new HashSet<>(ids);
        if (roundStoreMapper.selectCount(new LambdaQueryWrapper<GsRoundStore>()
            .eq(GsRoundStore::getRoundId, roundId).in(GsRoundStore::getId, idSet)) != idSet.size()) {
            throw new ServiceException("名单行不存在");
        }
        roundStoreMapper.delete(new LambdaQueryWrapper<GsRoundStore>()
            .eq(GsRoundStore::getRoundId, roundId).in(GsRoundStore::getId, idSet));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GsRoundImportVo importStores(Long roundId, InputStream input, String mode) {
        GsTenantGuard.requireBrandTenant();
        if (!MODE_REPLACE.equals(mode) && !MODE_APPEND.equals(mode)) {
            throw new ServiceException("导入方式只能是 replace（覆盖）或 append（追加）");
        }
        GsRound round = requireRound(roundId);
        requireStatus(round, GsRoundStatus.DRAFT, "只有草稿轮次可以导入名单，执行中的轮次请用增补门店");
        GsRoundStoreImportListener listener = new GsRoundStoreImportListener(this::enabledStoresByCode);
        try (InputStream in = FileMagic.prepareToCheckMagic(input)) {
            FileMagic format = FileMagic.valueOf(in);
            if (format != FileMagic.OLE2 && format != FileMagic.OOXML) {
                throw new ServiceException("请上传有效的xls或xlsx工作簿");
            }
            FastExcel.read(in, GsRoundStoreImportVo.class, listener).sheet().doRead();
        } catch (ExcelAnalysisException e) {
            if (e.getCause() instanceof ServiceException se) {
                throw se;
            }
            throw new ServiceException("Excel文件无法解析，请检查文件是否完整并使用名单导入模板");
        } catch (IOException e) {
            throw new ServiceException("读取导入文件失败");
        }
        if (listener.totalRows() == 0) {
            throw new ServiceException("没有可导入的数据，请填写名单导入模板后重试");
        }
        if (!listener.getErrors().isEmpty()) {
            // 整批不写入，不抛异常（不需要回滚），把逐行错误结构化返回，由控制器转成 R.fail
            List<GsRoundImportVo.Row> rows = listener.getErrors().stream()
                .map(e -> new GsRoundImportVo.Row(e.rowNum(), e.storeCode(), e.message())).toList();
            return new GsRoundImportVo(0, rows.size(), rows);
        }
        List<GsRoundStoreImportListener.Row> rows = listener.getRows();
        // 锁住轮次行并确认仍是草稿，避免与发布并发
        lockRound(round);
        try {
            if (MODE_REPLACE.equals(mode)) {
                roundStoreMapper.delete(new LambdaQueryWrapper<GsRoundStore>().eq(GsRoundStore::getRoundId, roundId));
            }
            Map<Long, GsRoundStore> exist = MODE_APPEND.equals(mode)
                ? roundStoreMapper.selectList(new LambdaQueryWrapper<GsRoundStore>().eq(GsRoundStore::getRoundId, roundId))
                .stream().collect(Collectors.toMap(GsRoundStore::getStoreId, r -> r)) : Map.of();
            List<GsRoundStore> inserts = new ArrayList<>();
            List<GsRoundStore> updates = new ArrayList<>();
            for (GsRoundStoreImportListener.Row r : rows) {
                GsRoundStore old = exist.get(r.storeId());
                GsRoundStore rs = new GsRoundStore();
                rs.setBasePrice(r.basePrice());
                if (old != null) {
                    // 追加时已在名单中的门店，更新基准价（只带主键和价格，分批批量更新）
                    rs.setId(old.getId());
                    updates.add(rs);
                } else {
                    rs.setRoundId(roundId);
                    rs.setStoreId(r.storeId());
                    inserts.add(rs);
                }
            }
            if (!updates.isEmpty()) {
                roundStoreMapper.updateBatchById(updates, 500);
            }
            if (!inserts.isEmpty()) {
                roundStoreMapper.insertBatch(inserts, 500);
            }
        } catch (DuplicateKeyException e) {
            throw new ServiceException("同一轮同一门店不能重复，请刷新后重试");
        }
        auditLogService.record(GsAuditLogService.BIZ_ROUND, roundId, "import_stores", null,
            Map.of("count", rows.size(), "mode", mode), null);
        return new GsRoundImportVo(rows.size(), 0, List.of());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GsRoundPublishVo publish(Long roundId) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = requireRound(roundId);
        GsRoundStateMachine.transit(round.getStatus(), GsRoundStatus.RUNNING);
        checkVersion(round.getProjectId(), round.getVersionId());
        roundExamService.requireUsable(round.getProjectId(), round.getExamVersionId());
        GsConfigVo config = configService.get();
        // 先条件更新 draft 到 running：拿到轮次行锁，之后名单的增删导入都要等本事务结束，
        // 并发发布也只有一个成功。名单与任务在同一事务内读取和生成
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsRound>()
            .eq(GsRound::getRoundId, roundId)
            .eq(GsRound::getStatus, GsRoundStatus.DRAFT)
            .set(GsRound::getStatus, GsRoundStatus.RUNNING)
            .set(GsRound::getConfigSnapshot, QuestionnaireJson.write(config))
            .set(GsRound::getPublishedBy, currentUserId())
            .set(GsRound::getPublishedTime, new Date()));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        List<GsRoundStore> list = roundStoreMapper.selectList(new LambdaQueryWrapper<GsRoundStore>()
            .eq(GsRoundStore::getRoundId, roundId).orderByAsc(GsRoundStore::getId));
        if (list.isEmpty()) {
            throw new ServiceException("名单为空，不能发布");
        }
        Map<Long, GsStore> stores = loadStores(list.stream().map(GsRoundStore::getStoreId).collect(Collectors.toSet()));
        List<String> bad = new ArrayList<>();
        for (GsRoundStore r : list) {
            GsStore s = stores.get(r.getStoreId());
            if (s == null) {
                bad.add("编号 " + r.getStoreId() + "（已删除）");
            } else if (!"0".equals(s.getStatus())) {
                bad.add(s.getStoreCode() + "（已停用）");
            }
        }
        if (!bad.isEmpty()) {
            throw new ServiceException("名单中有门店不可用，请先从名单移除：" + String.join("、", bad));
        }
        List<GsTask> tasks = new ArrayList<>(list.size());
        for (GsRoundStore r : list) {
            tasks.add(buildTask(round, stores.get(r.getStoreId()), r.getBasePrice()));
        }
        try {
            taskMapper.insertBatch(tasks, 500);
        } catch (DuplicateKeyException e) {
            throw new ServiceException("同一轮同一门店不能重复，请刷新后重试");
        }
        auditLogService.record(GsAuditLogService.BIZ_ROUND, roundId, "publish",
            Map.of("status", GsRoundStatus.DRAFT), Map.of("status", GsRoundStatus.RUNNING, "taskCount", tasks.size()), null);
        auditLogService.recordAll(GsAuditLogService.BIZ_TASK, tasks.stream().map(GsTask::getTaskId).toList(),
            "create", null, Map.of("status", GsTaskStatus.UNASSIGNED, "roundId", roundId), "轮次发布");
        return new GsRoundPublishVo(tasks.size());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void closing(Long roundId) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = requireRound(roundId);
        transit(round, GsRoundStatus.CLOSING, "closing");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finish(Long roundId) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = requireRound(roundId);
        // 先条件更新拿到轮次行锁（增补门店也要锁这一行），再检查任务；不满足时抛异常整体回滚
        transit(round, GsRoundStatus.FINISHED, "finish");
        long open = taskMapper.selectCount(new LambdaQueryWrapper<GsTask>()
            .eq(GsTask::getRoundId, roundId)
            .notIn(GsTask::getStatus, GsTaskStatus.RELEASED, GsTaskStatus.CANCELLED));
        long openAppeals = appealMapper.selectCount(new LambdaQueryWrapper<GsAppeal>()
            .eq(GsAppeal::getRoundId, roundId).ne(GsAppeal::getStatus, GsAppealStatus.CLOSED));
        List<GsTask> latest = taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
            .select(GsTask::getReleasedTime)
            .eq(GsTask::getRoundId, roundId).eq(GsTask::getStatus, GsTaskStatus.RELEASED)
            .isNotNull(GsTask::getReleasedTime)
            .orderByDesc(GsTask::getReleasedTime).last("limit 1"));
        Date latestReleased = latest.isEmpty() ? null : latest.get(0).getReleasedTime();
        List<String> blockers = GsRoundFinishRules.blockers(open, openAppeals, latestReleased,
            GsAppealRules.windowDaysOf(round.getConfigSnapshot()), new Date());
        if (!blockers.isEmpty()) {
            throw new ServiceException(GsRoundFinishRules.message(blockers));
        }
        baseMapper.update(null, new LambdaUpdateWrapper<GsRound>()
            .eq(GsRound::getRoundId, roundId).set(GsRound::getFinishedTime, new Date()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeExam(Long roundId, Long examVersionId) {
        GsTenantGuard.requireBrandTenant();
        GsRound round = requireRound(roundId);
        if (!GsRoundStatus.RUNNING.equals(round.getStatus()) && !GsRoundStatus.CLOSING.equals(round.getStatus())) {
            throw new ServiceException("只有执行中或收尾中的轮次可以更换考试，草稿轮次请直接修改");
        }
        if (!Boolean.TRUE.equals(round.getAdmissionRequired())) {
            throw new ServiceException("本轮不要求准入，不需要考试");
        }
        if (Objects.equals(round.getExamVersionId(), examVersionId)) {
            throw new ServiceException("本轮已在使用该版本");
        }
        roundExamService.requireUsable(round.getProjectId(), examVersionId);
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsRound>()
            .eq(GsRound::getRoundId, roundId)
            .eq(GsRound::getStatus, round.getStatus())
            .set(GsRound::getExamVersionId, examVersionId));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        Map<String, Object> before = new HashMap<>();
        before.put("examVersionId", round.getExamVersionId());
        Map<String, Object> after = new HashMap<>();
        after.put("examVersionId", examVersionId);
        auditLogService.record(GsAuditLogService.BIZ_ROUND, roundId, "change_exam", before, after, null);
    }

    @Override
    public List<GsExamOptionVo> examOptions(Long projectId) {
        GsTenantGuard.requireBrandTenant();
        return roundExamService.options(projectId);
    }

    /**
     * 锁轮次行：对“仍是当前状态”的轮次做一次空更新取得行锁，直到事务结束。
     * 行数为 0 说明状态已被别人改变
     */
    private void lockRound(GsRound round) {
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsRound>()
            .eq(GsRound::getRoundId, round.getRoundId())
            .eq(GsRound::getStatus, round.getStatus())
            .eq(GsRound::getVersionId, round.getVersionId())
            .setSql("status = status"));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
    }

    /** 轮次状态变更的统一入口：状态机检查 + 带当前状态的条件更新 + 审计 */
    private void transit(GsRound round, String target, String action) {
        GsRoundStateMachine.transit(round.getStatus(), target);
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsRound>()
            .eq(GsRound::getRoundId, round.getRoundId())
            .eq(GsRound::getStatus, round.getStatus())
            .set(GsRound::getStatus, target));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        auditLogService.record(GsAuditLogService.BIZ_ROUND, round.getRoundId(), action,
            Map.of("status", round.getStatus()), Map.of("status", target), null);
    }

    private static GsTask buildTask(GsRound round, GsStore s, BigDecimal basePrice) {
        GsTask t = new GsTask();
        t.setRoundId(round.getRoundId());
        t.setProjectId(round.getProjectId());
        t.setStoreId(s.getStoreId());
        t.setStoreCode(s.getStoreCode());
        t.setStoreName(s.getStoreName());
        t.setProvince(s.getProvince());
        t.setCity(s.getCity());
        t.setRegion(s.getRegion());
        t.setSubRegion(s.getSubRegion());
        t.setAddress(s.getAddress());
        t.setBasePrice(basePrice);
        t.setFinalPrice(basePrice);
        t.setVersionId(round.getVersionId());
        t.setStatus(GsTaskStatus.UNASSIGNED);
        return t;
    }

    private Map<String, GsStore> enabledStoresByCode(Collection<String> codes) {
        Map<String, GsStore> map = new HashMap<>();
        for (List<String> part : CollUtil.split(codes, 500)) {
            for (GsStore s : storeMapper.selectList(new LambdaQueryWrapper<GsStore>()
                .in(GsStore::getStoreCode, part).eq(GsStore::getStatus, "0"))) {
                map.put(s.getStoreCode(), s);
            }
        }
        return map;
    }

    private Map<Long, GsStore> loadStores(Collection<Long> ids) {
        Map<Long, GsStore> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        for (List<Long> part : CollUtil.split(ids, 500)) {
            for (GsStore s : storeMapper.selectList(new LambdaQueryWrapper<GsStore>().in(GsStore::getStoreId, part))) {
                map.put(s.getStoreId(), s);
            }
        }
        return map;
    }

    private GsRound requireRound(Long roundId) {
        GsRound round = roundId == null ? null : baseMapper.selectById(roundId);
        if (round == null) {
            throw new ServiceException("轮次不存在");
        }
        return round;
    }

    private static void requireStatus(GsRound round, String status, String message) {
        if (!status.equals(round.getStatus())) {
            throw new ServiceException(message);
        }
    }

    private static void checkDates(GsRoundBo bo) {
        if (bo.getEndDate().isBefore(bo.getStartDate())) {
            throw new ServiceException("结束日期不能早于开始日期");
        }
    }

    /** 项目存在且进行中；版本属于该项目下的问卷，版本与问卷都可用 */
    private void checkVersion(Long projectId, Long versionId) {
        GsProject project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new ServiceException("项目不存在");
        }
        if (!"0".equals(project.getStatus())) {
            throw new ServiceException("项目已归档，不能使用");
        }
        GsQuestionnaireVersion v = versionMapper.selectById(versionId);
        if (v == null) {
            throw new ServiceException("问卷版本不存在");
        }
        GsQuestionnaire q = questionnaireMapper.selectById(v.getQuestionnaireId());
        if (q == null || !projectId.equals(q.getProjectId())) {
            throw new ServiceException("问卷版本不属于该项目下的问卷");
        }
        if (!"0".equals(v.getStatus()) || !"0".equals(q.getStatus())) {
            throw new ServiceException("问卷或问卷版本已停用，不能使用");
        }
    }

    private static void fill(GsRound round, GsRoundBo bo) {
        round.setProjectId(bo.getProjectId());
        round.setRoundName(bo.getRoundName().trim());
        round.setVersionId(bo.getVersionId());
        round.setStartDate(bo.getStartDate());
        round.setEndDate(bo.getEndDate());
        round.setAdmissionRequired(Boolean.TRUE.equals(bo.getAdmissionRequired()));
        round.setExamVersionId(examVersionOf(bo));
    }

    /** 不要求准入的轮次不需要考试 */
    private static Long examVersionOf(GsRoundBo bo) {
        return Boolean.TRUE.equals(bo.getAdmissionRequired()) ? bo.getExamVersionId() : null;
    }

    private static Long currentUserId() {
        try {
            return LoginHelper.getUserId();
        } catch (Exception e) {
            return null;
        }
    }

    private List<GsRoundVo> toVos(List<GsRound> rounds) {
        if (rounds.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> projectIds = rounds.stream().map(GsRound::getProjectId).collect(Collectors.toSet());
        Set<Long> versionIds = rounds.stream().map(GsRound::getVersionId).collect(Collectors.toSet());
        Set<Long> roundIds = rounds.stream().map(GsRound::getRoundId).collect(Collectors.toSet());
        Map<Long, String> projectNames = projectMapper.selectByIds(projectIds).stream()
            .collect(Collectors.toMap(GsProject::getProjectId, GsProject::getProjectName));
        Map<Long, GsQuestionnaireVersion> versions = versionMapper.selectByIds(versionIds).stream()
            .collect(Collectors.toMap(GsQuestionnaireVersion::getVersionId, v -> v));
        Map<Long, GsQuestionnaire> questionnaires = versions.isEmpty() ? Map.of()
            : questionnaireMapper.selectByIds(versions.values().stream().map(GsQuestionnaireVersion::getQuestionnaireId).collect(Collectors.toSet()))
            .stream().collect(Collectors.toMap(GsQuestionnaire::getQuestionnaireId, q -> q));
        Map<Long, Long> storeCounts = countBy(roundStoreMapper.selectMaps(new QueryWrapper<GsRoundStore>()
            .select("round_id", "count(*) as cnt").in("round_id", roundIds).groupBy("round_id")));
        Map<Long, Long> taskCounts = countBy(taskMapper.selectMaps(new QueryWrapper<GsTask>()
            .select("round_id", "count(*) as cnt").in("round_id", roundIds).groupBy("round_id")));
        Map<Long, GsExamOptionVo> exams = roundExamService.labels(rounds.stream().map(GsRound::getExamVersionId).toList());
        List<GsRoundVo> list = new ArrayList<>(rounds.size());
        for (GsRound r : rounds) {
            GsRoundVo vo = new GsRoundVo();
            vo.setRoundId(r.getRoundId());
            vo.setProjectId(r.getProjectId());
            vo.setProjectName(projectNames.get(r.getProjectId()));
            vo.setRoundName(r.getRoundName());
            vo.setVersionId(r.getVersionId());
            GsQuestionnaireVersion v = versions.get(r.getVersionId());
            if (v != null) {
                vo.setVersionNo(v.getVersionNo());
                vo.setVersionName(v.getVersionName());
                vo.setQuestionnaireId(v.getQuestionnaireId());
                GsQuestionnaire q = questionnaires.get(v.getQuestionnaireId());
                if (q != null) {
                    vo.setQuestionnaireName(q.getQuestionnaireName());
                }
            }
            vo.setStartDate(r.getStartDate());
            vo.setEndDate(r.getEndDate());
            vo.setAdmissionRequired(r.getAdmissionRequired());
            vo.setExamVersionId(r.getExamVersionId());
            GsExamOptionVo exam = r.getExamVersionId() == null ? null : exams.get(r.getExamVersionId());
            if (exam != null) {
                vo.setExamPaperId(exam.paperId());
                vo.setExamPaperName(exam.paperName());
                vo.setExamVersionNo(exam.versionNo());
            }
            vo.setStatus(r.getStatus());
            vo.setStoreCount(storeCounts.getOrDefault(r.getRoundId(), 0L));
            vo.setTaskCount(taskCounts.getOrDefault(r.getRoundId(), 0L));
            vo.setPublishedTime(r.getPublishedTime());
            vo.setFinishedTime(r.getFinishedTime());
            vo.setCreateTime(r.getCreateTime());
            list.add(vo);
        }
        return list;
    }

    private static Map<Long, Long> countBy(List<Map<String, Object>> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Map<String, Object> m : rows) {
            map.put(((Number) m.get("round_id")).longValue(), ((Number) m.get("cnt")).longValue());
        }
        return map;
    }
}
