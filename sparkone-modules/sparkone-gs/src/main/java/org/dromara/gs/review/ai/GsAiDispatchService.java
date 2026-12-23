package org.dromara.gs.review.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerItemMapper;
import org.dromara.gs.questionnaire.engine.AnswerValueValidator;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.review.FinalAnswerComposer;
import org.dromara.gs.review.service.GsReviewData;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.RejectedExecutionException;

/**
 * AI 判定分发与执行。
 * <ul>
 * <li>提交成功后在提交事务里调用 {@link #dispatch}：清掉旧的 AI 层，为每道“没被跳过的 AI 计分题”插入 AI 层；
 * 事务提交后异步判定。{@code gs.ai.mode=off} 时全部立即记为 failed 转 CK；未作答的题直接记 0 分。</li>
 * <li>判定结果写入用 {@code judge_status = 'pending'} 做条件，补正重提重新分发（旧 AI 行已被删除）不会被旧线程的结果覆盖。</li>
 * <li>{@link #retryStale}：定时重试长时间仍为 pending 的项。</li>
 * </ul>
 *
 * @author jin
 */
@Slf4j
@Service
public class GsAiDispatchService {

    public static final String MODE_OFF = "off";
    public static final String MODE_MOCK = "mock";
    /** 单次重试扫描的上限 */
    static final int RETRY_BATCH = 500;

    private final GsAnswerItemMapper itemMapper;
    private final GsTaskMapper taskMapper;
    private final GsReviewData reviewData;
    private final GsAiScorer scorer;
    private final TaskExecutor executor;
    private final String mode;

    @Autowired
    public GsAiDispatchService(GsAnswerItemMapper itemMapper, GsTaskMapper taskMapper, GsReviewData reviewData,
                               GsAiScorer scorer, @Qualifier(GsAiConfig.EXECUTOR) TaskExecutor executor,
                               @Value("${gs.ai.mode:off}") String mode) {
        this.itemMapper = itemMapper;
        this.taskMapper = taskMapper;
        this.reviewData = reviewData;
        this.scorer = scorer;
        this.executor = executor;
        this.mode = mode == null ? MODE_OFF : mode.trim().toLowerCase();
    }

    public boolean enabled() {
        return !MODE_OFF.equals(mode);
    }

    /**
     * 分发。须在任务所属租户上下文、提交（或补正重提）的事务里调用。事务提交后才会异步判定
     */
    public void dispatch(GsTask task, GsAnswerSheet sheet) {
        itemMapper.delete(new LambdaQueryWrapper<GsAnswerItem>()
            .eq(GsAnswerItem::getSheetId, sheet.getSheetId()).eq(GsAnswerItem::getLayer, GsAnswerLayer.AI));
        GsReviewData.VersionInfo version = reviewData.version(task.getVersionId());
        List<GsAnswerItem> existing = reviewData.itemsBySheet(List.of(sheet.getSheetId())).getOrDefault(sheet.getSheetId(), List.of());
        FinalAnswerComposer.Result composed = FinalAnswerComposer.compose(version.schema(),
            GsReviewData.layers(existing), version.scoreMode());
        boolean anyPending = false;
        Date now = new Date();
        for (QuestionnaireSchema.Question q : version.schema().questions()) {
            if (!"ai".equals(q.scoreSource) || !q.scored() || composed.skipped().contains(q.key)) {
                continue;
            }
            Object answer = composed.questions().get(q.key).answer();
            GsAnswerItem item = new GsAnswerItem();
            item.setTenantId(task.getTenantId());
            item.setSheetId(sheet.getSheetId());
            item.setTaskId(task.getTaskId());
            item.setQuestionKey(q.key);
            item.setLayer(GsAnswerLayer.AI);
            item.setJudgeAttempts(0);
            item.setUpdateTime(now);
            if (!enabled() || Boolean.TRUE.equals(q.hiddenFromVisitor)) {
                // 对访问员隐藏的题没有访问员作答（由 CK 作答），不能按“未作答”记 0 分，直接转 CK
                item.setJudgeStatus(FinalAnswerComposer.JUDGE_FAILED);
                item.setComment(enabled() ? "对访问员隐藏的题，转 CK 判定" : "AI 未启用，转 CK 判定");
                item.setValue(QuestionnaireJson.write(Map.of()));
            } else if (answer == null && !AnswerValueValidator.isAttachmentKind(q.kind)) {
                item.setJudgeStatus(FinalAnswerComposer.JUDGE_OK);
                item.setComment("未作答，记 0 分");
                item.setValue(QuestionnaireJson.write(Map.of("judged", 0)));
            } else {
                item.setJudgeStatus(FinalAnswerComposer.JUDGE_PENDING);
                item.setValue(QuestionnaireJson.write(Map.of()));
                anyPending = true;
            }
            itemMapper.insert(item);
        }
        if (anyPending) {
            String tenantId = task.getTenantId();
            Long sheetId = sheet.getSheetId();
            afterCommit(() -> submitAsync(tenantId, sheetId));
        }
    }

    private void submitAsync(String tenantId, Long sheetId) {
        try {
            executor.execute(() -> {
                try {
                    TenantHelper.dynamic(tenantId, () -> processSheet(sheetId));
                } catch (Exception e) {
                    // 保持 pending，重试定时任务接手
                    log.warn("答卷 {} 的 AI 判定异常：{}", sheetId, e.getMessage());
                }
            });
        } catch (RejectedExecutionException e) {
            log.warn("AI 判定线程池已满，答卷 {} 交给重试任务", sheetId);
        }
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    /** 判定某答卷下所有 pending 的 AI 项（须在任务所属租户上下文中调用） */
    int processSheet(Long sheetId) {
        List<GsAnswerItem> pending = itemMapper.selectList(new LambdaQueryWrapper<GsAnswerItem>()
            .eq(GsAnswerItem::getSheetId, sheetId).eq(GsAnswerItem::getLayer, GsAnswerLayer.AI)
            .eq(GsAnswerItem::getJudgeStatus, FinalAnswerComposer.JUDGE_PENDING));
        return processItems(pending);
    }

    /** 逐项判定（须在项所属租户上下文中调用）。返回处理的项数 */
    int processItems(List<GsAnswerItem> pending) {
        int n = 0;
        Map<Long, List<GsAnswerItem>> bySheet = new LinkedHashMap<>();
        for (GsAnswerItem it : pending) {
            bySheet.computeIfAbsent(it.getSheetId(), k -> new ArrayList<>()).add(it);
        }
        for (Map.Entry<Long, List<GsAnswerItem>> e : bySheet.entrySet()) {
            try {
                n += processSheetItems(e.getKey(), e.getValue());
            } catch (Exception ex) {
                // 单张答卷异常不影响同租户其他答卷，保持 pending 等下次重试
                log.warn("答卷 {} 的 AI 判定处理异常：{}", e.getKey(), ex.getMessage());
            }
        }
        return n;
    }

    private int processSheetItems(Long sheetId, List<GsAnswerItem> items) {
        GsTask task = taskMapper.selectById(items.get(0).getTaskId());
        GsReviewData.VersionInfo version = null;
        if (task != null) {
            try {
                version = reviewData.version(task.getVersionId());
            } catch (ServiceException ex) {
                version = null;
            }
        }
        if (version == null) {
            // 任务或问卷版本已不存在，不会再有结果，直接记 failed 转 CK，避免一直停在 pending
            for (GsAnswerItem it : items) {
                write(it, new GsAiJudge.Outcome("failed", null, "任务或问卷版本不存在，转 CK 判定",
                    (it.getJudgeAttempts() == null ? 0 : it.getJudgeAttempts()) + 1));
            }
            return items.size();
        }
        List<GsAnswerItem> all = reviewData.itemsBySheet(List.of(sheetId)).getOrDefault(sheetId, List.of());
        FinalAnswerComposer.Result composed = FinalAnswerComposer.compose(version.schema(),
            GsReviewData.layers(all), version.scoreMode());
        Map<String, QuestionnaireSchema.Question> byKey = new LinkedHashMap<>();
        version.schema().questions().forEach(q -> byKey.put(q.key, q));
        for (GsAnswerItem it : items) {
            QuestionnaireSchema.Question q = byKey.get(it.getQuestionKey());
            int prior = it.getJudgeAttempts() == null ? 0 : it.getJudgeAttempts();
            GsAiJudge.Outcome o;
            if (q == null) {
                o = new GsAiJudge.Outcome("failed", null, "题目已不存在", prior + 1);
            } else if (!q.scored()) {
                o = new GsAiJudge.Outcome("failed", null, "此题不计分，停止判定", prior + 1);
            } else if (!enabled()) {
                o = new GsAiJudge.Outcome("failed", null, "AI 未启用，转 CK 判定", prior + 1);
            } else {
                FinalAnswerComposer.Final f = composed.questions().get(q.key);
                o = GsAiJudge.decide(prior, q.score, () -> scorer.score(new GsAiScorer.Request(
                    task.getTaskId(), q.key, q.kind, q.title, f == null ? null : f.answer(), q.score)));
            }
            write(it, o);
        }
        return items.size();
    }

    /** 带 pending 条件写回：补正重提后旧项已被删除或状态已变，更新不到行，结果丢弃 */
    private void write(GsAnswerItem it, GsAiJudge.Outcome o) {
        LambdaUpdateWrapper<GsAnswerItem> w = new LambdaUpdateWrapper<GsAnswerItem>()
            .eq(GsAnswerItem::getItemId, it.getItemId())
            .eq(GsAnswerItem::getJudgeStatus, FinalAnswerComposer.JUDGE_PENDING)
            .set(GsAnswerItem::getJudgeStatus, o.status())
            .set(GsAnswerItem::getJudgeAttempts, o.attempts())
            .set(GsAnswerItem::getUpdateTime, new Date());
        if ("ok".equals(o.status())) {
            w.set(GsAnswerItem::getValue, QuestionnaireJson.write(Map.of("judged", o.score())));
        }
        if (o.comment() != null) {
            w.set(GsAnswerItem::getComment, o.comment());
        }
        itemMapper.update(null, w);
    }

    /**
     * 重试长时间仍为 pending 的项（所有租户，逐租户在租户上下文里执行）。定时任务与开发环境手工触发共用
     *
     * @param olderThan 最近一次更新早于多久之前的 pending 才重试
     * @return 处理的项数
     */
    public int retryStale(Duration olderThan) {
        Date cutoff = new Date(System.currentTimeMillis() - olderThan.toMillis());
        List<GsAnswerItem> found = TenantHelper.ignore(() -> itemMapper.selectList(new LambdaQueryWrapper<GsAnswerItem>()
            .select(GsAnswerItem::getTenantId, GsAnswerItem::getItemId)
            .eq(GsAnswerItem::getLayer, GsAnswerLayer.AI)
            .eq(GsAnswerItem::getJudgeStatus, FinalAnswerComposer.JUDGE_PENDING)
            .le(GsAnswerItem::getUpdateTime, cutoff)
            .orderByAsc(GsAnswerItem::getUpdateTime)
            .last("limit " + RETRY_BATCH)));
        Map<String, Set<Long>> byTenant = new LinkedHashMap<>();
        for (GsAnswerItem it : found) {
            byTenant.computeIfAbsent(it.getTenantId(), k -> new LinkedHashSet<>()).add(it.getItemId());
        }
        int total = 0;
        for (Map.Entry<String, Set<Long>> e : byTenant.entrySet()) {
            try {
                Integer n = TenantHelper.dynamic(e.getKey(), () -> processItems(itemMapper.selectList(
                    new LambdaQueryWrapper<GsAnswerItem>().in(GsAnswerItem::getItemId, e.getValue())
                        .eq(GsAnswerItem::getJudgeStatus, FinalAnswerComposer.JUDGE_PENDING))));
                total += n == null ? 0 : n;
            } catch (Exception ex) {
                log.error("租户 {} 的 AI 判定重试失败", e.getKey(), ex);
            }
        }
        return total;
    }
}
