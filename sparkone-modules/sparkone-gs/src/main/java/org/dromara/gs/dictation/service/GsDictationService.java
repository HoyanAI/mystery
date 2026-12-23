package org.dromara.gs.dictation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.service.GsAppTaskAccess;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.dictation.GsDictationRules;
import org.dromara.gs.dictation.GsDictationStatus;
import org.dromara.gs.dictation.config.GsDictationConfig;
import org.dromara.gs.dictation.domain.GsDictation;
import org.dromara.gs.dictation.domain.bo.GsDictationOrganizeBo;
import org.dromara.gs.dictation.domain.vo.GsDictationSubmitVo;
import org.dromara.gs.dictation.domain.vo.GsDictationVo;
import org.dromara.gs.dictation.mapper.GsDictationMapper;
import org.dromara.gs.questionnaire.engine.JumpEngine;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.review.service.GsReviewData;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.RejectedExecutionException;

/**
 * 访问员端口述：上传录音、异步转写与整理、查询、改原文后重新整理。
 * <ul>
 * <li>上传：先校验时长、文件（扩展名、文件头、大小），再无锁预检题目与任务，写入对象存储（事务外），
 * 最后在任务所属租户里开事务锁任务行，复核后建答卷并插记录；插记录失败则删除对象。</li>
 * <li>异步处理在专用有界线程池里、任务所属租户上下文中执行；结果写入带 {@code status = 'transcribing'} 条件，
 * 重试定时任务与异步线程重复处理同一条记录时只有一方生效。</li>
 * <li>口述结果只是填写辅助，最终答案仍由访问员通过保存接口写入。</li>
 * </ul>
 *
 * @author jin
 */
@Slf4j
@Service
public class GsDictationService {

    public static final String UNAVAILABLE = "口述转写服务未开通，请手工填写";
    /** 单次重试扫描的上限 */
    static final int RETRY_BATCH = 50;

    private final GsDictationMapper mapper;
    private final GsTaskMapper taskMapper;
    private final GsAppTaskAccess access;
    private final GsObjectStore store;
    private final GsSpeechService speech;
    private final GsReviewData reviewData;
    private final TaskExecutor executor;
    private final String mode;

    @Autowired
    public GsDictationService(GsDictationMapper mapper, GsTaskMapper taskMapper, GsAppTaskAccess access,
                              GsObjectStore store, GsSpeechService speech, GsReviewData reviewData,
                              @Qualifier(GsDictationConfig.EXECUTOR) TaskExecutor executor,
                              @Value("${gs.speech.mode:off}") String mode) {
        this.mapper = mapper;
        this.taskMapper = taskMapper;
        this.access = access;
        this.store = store;
        this.speech = speech;
        this.reviewData = reviewData;
        this.executor = executor;
        this.mode = mode == null ? GsSpeechService.MODE_OFF : mode.trim().toLowerCase();
    }

    public boolean enabled() {
        return !GsSpeechService.MODE_OFF.equals(mode);
    }

    // ---------------------------------------------------------------- 上传

    public GsDictationSubmitVo upload(Long taskId, String questionKey, Integer durationSec, MultipartFile file, Long versionId) {
        if (!enabled()) {
            throw new ServiceException(UNAVAILABLE);
        }
        Long visitorId = VisitorScope.requireVisitorId();
        if (taskId == null) {
            throw new ServiceException("任务编号不能为空");
        }
        if (questionKey == null || questionKey.isBlank()) {
            throw new ServiceException("题目标识不能为空");
        }
        GsDictationRules.validateDuration(durationSec);
        if (file == null || file.isEmpty()) {
            throw new ServiceException("录音文件不能为空");
        }
        String ext = GsDictationRules.validateFile(file.getOriginalFilename(), file.getContentType(), file.getSize(), readHead(file));
        String key = questionKey.trim();
        GsTask owned = access.requireOwnedTask(taskId);
        // 无锁预检：题目、任务与答卷可写、数量。拒绝的请求不会写入存储
        access.read(owned, () -> {
            GsAppTaskAccess.checkVersion(owned, versionId);
            precheck(owned, visitorId, key);
            return null;
        });

        long id = IdWorker.getId();
        String objectKey = objectKey(owned.getTenantId(), taskId, id, ext);
        String contentType = GsDictationRules.contentTypeOf(ext);
        try (InputStream in = file.getInputStream()) {
            store.put(objectKey, in, file.getSize(), contentType);
        } catch (IOException e) {
            deleteQuietly(objectKey);
            throw new ServiceException("录音保存失败，请重试");
        } catch (RuntimeException e) {
            deleteQuietly(objectKey);
            throw e;
        }
        try {
            access.write(taskId, ctx -> {
                GsAppTaskAccess.checkVersion(ctx.task(), versionId);
                GsAnswerSheet existing = access.findSheet(taskId, ctx.visitorId());
                GsAppTaskAccess.requireWritableSheet(existing);
                requireQuestion(ctx.task(), existing, key);
                requireCapacity(taskId, ctx.visitorId(), key);
                GsAnswerSheet sheet = access.ensureSheet(ctx);
                GsDictation d = new GsDictation();
                d.setDictationId(id);
                d.setTenantId(ctx.task().getTenantId());
                d.setSheetId(sheet.getSheetId());
                d.setTaskId(taskId);
                d.setVisitorId(ctx.visitorId());
                d.setQuestionKey(key);
                d.setObjectKey(objectKey);
                d.setStore(store.mode());
                d.setContentType(contentType);
                d.setFileSize(file.getSize());
                d.setDurationSec(durationSec);
                d.setStatus(GsDictationStatus.TRANSCRIBING);
                d.setAttempts(0);
                d.setUpdateTime(new Date());
                mapper.insert(d);
                return null;
            });
        } catch (RuntimeException e) {
            deleteQuietly(objectKey);
            throw e;
        }
        submitAsync(owned.getTenantId(), id);
        GsDictationSubmitVo vo = new GsDictationSubmitVo();
        vo.setDictationId(id);
        vo.setStatus(GsDictationStatus.TRANSCRIBING);
        return vo;
    }

    static String objectKey(String tenantId, Long taskId, long id, String ext) {
        return "gs/" + tenantId + "/" + taskId + "/dictation/" + id + "." + ext;
    }

    private static byte[] readHead(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(GsDictationRules.HEAD_LENGTH);
        } catch (IOException e) {
            throw new ServiceException("录音文件读取失败，请重试");
        }
    }

    /** 任务所属租户上下文里的预检（不加锁） */
    private void precheck(GsTask task, Long visitorId, String questionKey) {
        GsAppTaskAccess.requireWritableStatus(task);
        GsAnswerSheet sheet = access.findSheet(task.getTaskId(), visitorId);
        GsAppTaskAccess.requireWritableSheet(sheet);
        requireQuestion(task, sheet, questionKey);
        requireCapacity(task.getTaskId(), visitorId, questionKey);
    }

    /** 检查题型、转写开关及本人已保存作答决定的跳转。 */
    private void requireQuestion(GsTask task, GsAnswerSheet sheet, String questionKey) {
        GsAppTaskAccess.Visible v = access.visibleSchema(task.getVersionId());
        QuestionnaireSchema.Question q = v.schema().questions().stream()
            .filter(x -> x.key.equals(questionKey)).findFirst().orElse(null);
        GsDictationRules.requireEligible(q);
        Map<String, Object> answers = new LinkedHashMap<>();
        if (sheet != null) {
            for (var item : reviewData.itemsBySheet(List.of(sheet.getSheetId())).getOrDefault(sheet.getSheetId(), List.of())) {
                if (GsAnswerLayer.VISITOR.equals(item.getLayer())) {
                    answers.put(item.getQuestionKey(), GsReviewData.parse(item.getValue()));
                }
            }
        }
        if (JumpEngine.compute(v.full(), answers).skipped().contains(questionKey)) {
            throw new ServiceException("当前作答已跳过该题，不能新增口述");
        }
    }

    private void requireCapacity(Long taskId, Long visitorId, String questionKey) {
        long n = mapper.selectCount(new LambdaQueryWrapper<GsDictation>()
            .eq(GsDictation::getTaskId, taskId).eq(GsDictation::getVisitorId, visitorId)
            .eq(GsDictation::getQuestionKey, questionKey)
            .in(GsDictation::getStatus, GsDictationStatus.DONE, GsDictationStatus.TRANSCRIBING));
        if (n >= GsDictationRules.MAX_PER_QUESTION) {
            throw new ServiceException("该题最多保留 " + GsDictationRules.MAX_PER_QUESTION + " 条口述记录");
        }
    }

    private void deleteQuietly(String objectKey) {
        try {
            store.delete(objectKey);
        } catch (RuntimeException e) {
            log.warn("口述录音清理失败 {}：{}", objectKey, e.getMessage());
        }
    }

    // ---------------------------------------------------------------- 查询

    public GsDictationVo get(Long id) {
        GsDictation record = requireOwned(id);
        GsAppTaskAccess.requireContentReadable(access.requireOwnedTask(record.getTaskId()));
        return toVo(record);
    }

    public List<GsDictationVo> list(Long taskId, String questionKey) {
        if (taskId == null || questionKey == null || questionKey.isBlank()) {
            throw new ServiceException("任务编号与题目标识不能为空");
        }
        GsAppTaskAccess.requireContentReadable(access.requireOwnedTask(taskId));
        return VisitorScope.listOwned(mapper, new LambdaQueryWrapper<GsDictation>()
                .eq(GsDictation::getTaskId, taskId).eq(GsDictation::getQuestionKey, questionKey.trim())
                .orderByDesc(GsDictation::getCreateTime).orderByDesc(GsDictation::getDictationId),
            GsDictation::getVisitorId).stream().map(GsDictationService::toVo).toList();
    }

    private GsDictation requireOwned(Long id) {
        GsDictation d = VisitorScope.oneOwned(mapper,
            new LambdaQueryWrapper<GsDictation>().eq(GsDictation::getDictationId, id), GsDictation::getVisitorId);
        if (d == null) {
            throw new ServiceException("口述记录不存在");
        }
        return d;
    }

    static GsDictationVo toVo(GsDictation d) {
        GsDictationVo vo = new GsDictationVo();
        vo.setDictationId(d.getDictationId());
        vo.setQuestionKey(d.getQuestionKey());
        vo.setStatus(d.getStatus());
        vo.setTranscript(d.getTranscript());
        vo.setOrganized(d.getOrganized());
        vo.setError(d.getError());
        vo.setDurationSec(d.getDurationSec());
        vo.setCreateTime(d.getCreateTime());
        return vo;
    }

    // ---------------------------------------------------------------- 重新整理

    /**
     * 改了原文后重新整理，同步返回。只有记录为 done、任务与答卷可写时允许；整理服务不可用时报错，记录保持原样
     */
    public GsDictationVo organize(Long id, GsDictationOrganizeBo bo) {
        if (!enabled()) {
            throw new ServiceException(UNAVAILABLE);
        }
        Long visitorId = VisitorScope.requireVisitorId();
        GsDictation d = requireOwned(id);
        if (!GsDictationStatus.DONE.equals(d.getStatus())) {
            throw new ServiceException("口述尚未转写完成，不能整理");
        }
        String text = d.getTranscript();
        // 传入的原文与库里相同视为没改，直接用库里的，不再校验长度
        if (bo != null && bo.getTranscript() != null && !bo.getTranscript().equals(d.getTranscript())
            && !bo.getTranscript().trim().equals(d.getTranscript() == null ? null : d.getTranscript().trim())) {
            text = bo.getTranscript().trim();
            if (text.length() > GsDictationRules.MAX_TRANSCRIPT) {
                throw new ServiceException("原文不能超过 " + GsDictationRules.MAX_TRANSCRIPT + " 字");
            }
        }
        if (text == null || text.isBlank()) {
            throw new ServiceException("原文不能为空");
        }
        GsTask owned = access.requireOwnedTask(d.getTaskId());
        String title = access.read(owned, () -> {
            GsAppTaskAccess.requireWritableStatus(owned);
            GsAppTaskAccess.requireWritableSheet(access.findSheet(owned.getTaskId(), visitorId));
            return titleOf(owned.getVersionId(), d.getQuestionKey());
        });

        GsSpeechService.Result r;
        try {
            r = speech.organize(text, title);
        } catch (RuntimeException e) {
            log.warn("口述 {} 整理异常：{}", id, e.getMessage());
            throw new ServiceException("整理服务暂不可用，请稍后重试或手工填写");
        }
        if (r == null || !r.ok() || r.text() == null) {
            throw new ServiceException("整理失败，请稍后重试或手工填写");
        }
        String finalText = text;
        return access.write(d.getTaskId(), ctx -> {
            GsAppTaskAccess.requireWritableSheet(access.findSheet(d.getTaskId(), ctx.visitorId()));
            int rows = mapper.update(null, new LambdaUpdateWrapper<GsDictation>()
                .eq(GsDictation::getDictationId, id)
                .eq(GsDictation::getVisitorId, ctx.visitorId())
                .eq(GsDictation::getStatus, GsDictationStatus.DONE)
                .set(GsDictation::getTranscript, finalText)
                .set(GsDictation::getOrganized, r.text())
                .set(GsDictation::getUpdateTime, new Date()));
            if (rows == 0) {
                throw new ServiceException("口述记录状态已变化，请刷新后重试");
            }
            return toVo(mapper.selectById(id));
        });
    }

    // ---------------------------------------------------------------- 异步转写与整理

    private void submitAsync(String tenantId, Long dictationId) {
        try {
            executor.execute(() -> {
                try {
                    TenantHelper.dynamic(tenantId, () -> process(dictationId));
                } catch (Exception e) {
                    // 保持 transcribing，重试定时任务接手
                    log.warn("口述 {} 异步处理异常：{}", dictationId, e.getMessage());
                }
            });
        } catch (RejectedExecutionException e) {
            log.warn("口述线程池已满，口述 {} 交给重试任务", dictationId);
        }
    }

    /** 处理一条转写中的记录（须在记录所属租户上下文中调用）。返回处理的条数 */
    int process(Long dictationId) {
        GsDictation d = mapper.selectById(dictationId);
        if (d == null || !GsDictationStatus.TRANSCRIBING.equals(d.getStatus())) {
            return 0;
        }
        return processRow(d);
    }

    int processRow(GsDictation d) {
        int prior = d.getAttempts() == null ? 0 : d.getAttempts();
        GsDictationJudge.Outcome o;
        if (!enabled()) {
            o = new GsDictationJudge.Outcome(GsDictationStatus.FAILED, null, null, UNAVAILABLE, prior + 1);
        } else {
            String title = titleOfTask(d);
            o = GsDictationJudge.decide(prior, () -> run(d, title));
        }
        write(d.getDictationId(), o);
        return 1;
    }

    private GsDictationJudge.Call run(GsDictation d, String title) {
        GsSpeechService.Result t = speech.transcribe(new GsSpeechService.Audio(d.getDictationId(), d.getStore(),
            d.getObjectKey(), d.getContentType(), d.getDurationSec() == null ? 0 : d.getDurationSec()));
        if (t == null || !t.ok() || t.text() == null) {
            return GsDictationJudge.Call.fail(t == null ? null : t.error());
        }
        GsSpeechService.Result o = speech.organize(t.text(), title);
        if (o == null || !o.ok() || o.text() == null) {
            return GsDictationJudge.Call.fail(o == null ? null : o.error());
        }
        return GsDictationJudge.Call.ok(new GsDictationJudge.Texts(t.text(), o.text()));
    }

    private String titleOfTask(GsDictation d) {
        GsTask task = taskMapper.selectById(d.getTaskId());
        return task == null ? "" : titleOf(task.getVersionId(), d.getQuestionKey());
    }

    private String titleOf(Long versionId, String questionKey) {
        try {
            return reviewData.version(versionId).schema().questions().stream()
                .filter(q -> q.key.equals(questionKey)).map(q -> q.title == null ? "" : q.title)
                .findFirst().orElse("");
        } catch (ServiceException e) {
            return "";
        }
    }

    /** 带 transcribing 条件写回：结果与重试重复写入、或记录已被处理时，更新不到行，结果丢弃 */
    int write(Long dictationId, GsDictationJudge.Outcome o) {
        LambdaUpdateWrapper<GsDictation> w = new LambdaUpdateWrapper<GsDictation>()
            .eq(GsDictation::getDictationId, dictationId)
            .eq(GsDictation::getStatus, GsDictationStatus.TRANSCRIBING)
            .set(GsDictation::getStatus, o.status())
            .set(GsDictation::getAttempts, o.attempts())
            .set(GsDictation::getUpdateTime, new Date());
        if (GsDictationStatus.DONE.equals(o.status())) {
            String t = o.transcript();
            if (t != null && t.length() > GsDictationRules.MAX_TRANSCRIPT) {
                t = t.substring(0, GsDictationRules.MAX_TRANSCRIPT);
            }
            w.set(GsDictation::getTranscript, t).set(GsDictation::getOrganized, o.organized());
        } else if (GsDictationStatus.FAILED.equals(o.status())) {
            String err = o.error() == null ? GsDictationJudge.DEFAULT_ERROR : o.error();
            w.set(GsDictation::getError, err.length() > 500 ? err.substring(0, 500) : err);
        }
        return mapper.update(null, w);
    }

    /**
     * 重试长时间仍为 transcribing 的记录（所有租户，逐租户在租户上下文里执行）。定时任务与开发环境手工触发共用
     *
     * @param olderThan 最近一次更新早于多久之前才重试
     * @return 处理的条数
     */
    public int retryStale(Duration olderThan) {
        Date cutoff = new Date(System.currentTimeMillis() - olderThan.toMillis());
        List<GsDictation> found = TenantHelper.ignore(() -> mapper.selectList(new LambdaQueryWrapper<GsDictation>()
            .select(GsDictation::getTenantId, GsDictation::getDictationId)
            .eq(GsDictation::getStatus, GsDictationStatus.TRANSCRIBING)
            .le(GsDictation::getUpdateTime, cutoff)
            .orderByAsc(GsDictation::getUpdateTime)
            .last("limit " + RETRY_BATCH)));
        Map<String, Set<Long>> byTenant = new LinkedHashMap<>();
        for (GsDictation d : found) {
            byTenant.computeIfAbsent(d.getTenantId(), k -> new LinkedHashSet<>()).add(d.getDictationId());
        }
        int total = 0;
        for (Map.Entry<String, Set<Long>> e : byTenant.entrySet()) {
            try {
                Integer n = TenantHelper.dynamic(e.getKey(), () -> {
                    int done = 0;
                    for (Long id : e.getValue()) {
                        try {
                            done += process(id);
                        } catch (Exception ex) {
                            // 单条异常不影响同租户其他记录，保持 transcribing 等下次重试
                            log.warn("口述 {} 重试异常：{}", id, ex.getMessage());
                        }
                    }
                    return done;
                });
                total += n == null ? 0 : n;
            } catch (Exception ex) {
                log.error("租户 {} 的口述重试失败", e.getKey(), ex);
            }
        }
        return total;
    }
}
