package org.dromara.gs.attachment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.service.GsAppTaskAccess;
import org.dromara.gs.answer.service.GsAnswerSubmissions;
import org.dromara.gs.attachment.GsAttachmentRules;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.domain.bo.GsAttachmentCompleteBo;
import org.dromara.gs.attachment.domain.bo.GsAttachmentInitBo;
import org.dromara.gs.attachment.domain.bo.GsAttachmentPartUrlsBo;
import org.dromara.gs.attachment.domain.vo.GsAttachmentInitVo;
import org.dromara.gs.attachment.domain.vo.GsAttachmentStateVo;
import org.dromara.gs.attachment.domain.vo.GsAttachmentUploadingVo;
import org.dromara.gs.attachment.domain.vo.GsAttachmentVo;
import org.dromara.gs.attachment.domain.vo.GsPartUrlVo;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.questionnaire.engine.AnswerValueValidator;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.task.domain.GsTask;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 访问员端附件：分片上传的初始化、续传查询、分片地址、合并、删除。
 * 所有操作都要求附件属于本人、任务承接人是本人、任务与答卷可写；写操作在任务所属租户里锁任务行后执行。
 *
 * @author jin
 */
@Slf4j
@Service
public class GsAttachmentService {

    private static final Duration PART_URL_TTL = Duration.ofHours(2);
    private static final Set<String> LIVE = Set.of(GsAttachmentStatus.UPLOADING, GsAttachmentStatus.MERGING,
        GsAttachmentStatus.SAVED);

    private final GsAttachmentMapper attachmentMapper;
    private final GsAppTaskAccess access;
    private final GsObjectStore store;
    private final GsAnswerSubmissions submissions;

    public GsAttachmentService(GsAttachmentMapper attachmentMapper, GsAppTaskAccess access,
                               GsObjectStore store, GsAnswerSubmissions submissions) {
        this.attachmentMapper = attachmentMapper;
        this.access = access;
        this.store = store;
        this.submissions = submissions;
    }

    /**
     * 初始化上传：校验题目、格式、大小、数量，建附件记录并初始化分片上传。第一次初始化会建答卷并把任务转为执行中
     */
    public GsAttachmentInitVo init(GsAttachmentInitBo bo) {
        return access.write(bo.getTaskId(), ctx -> {
            GsAppTaskAccess.checkVersion(ctx.task(), bo.getVersionId());
            GsAnswerSheet sheet = access.ensureSheet(ctx);
            QuestionnaireSchema.Question q = access.requireCurrentQuestion(ctx.task(), sheet, bo.getQuestionKey());
            if (!AnswerValueValidator.isAttachmentKind(q.kind)) {
                throw new ServiceException("该题不是附件题");
            }
            List<?> setting = q.extra.get("attachmentFormats") instanceof List<?> l ? l : null;
            String ext = GsAttachmentRules.validateInit(q.kind, setting, bo.getFileName(), bo.getContentType(), bo.getFileSize());
            // 续传复用：同一题、同名、同大小且仍在上传中的记录直接返回原编号，不占新名额
            GsAttachment reuse = attachmentMapper.selectOne(new LambdaQueryWrapper<GsAttachment>()
                .eq(GsAttachment::getSheetId, sheet.getSheetId())
                .eq(GsAttachment::getVisitorId, ctx.visitorId())
                .eq(GsAttachment::getQuestionKey, q.key)
                .eq(GsAttachment::getStatus, GsAttachmentStatus.UPLOADING)
                .eq(GsAttachment::getFileName, bo.getFileName().trim())
                .eq(GsAttachment::getFileSize, bo.getFileSize())
                .eq(GsAttachment::getStore, store.mode())
                .orderByDesc(GsAttachment::getAttachmentId).last("limit 1"), false);
            if (reuse != null) {
                GsAttachmentInitVo vo = new GsAttachmentInitVo();
                vo.setAttachmentId(reuse.getAttachmentId());
                vo.setPartSize(reuse.getPartSize());
                vo.setPartCount(reuse.getPartCount());
                return vo;
            }
            long live = attachmentMapper.selectCount(new LambdaQueryWrapper<GsAttachment>()
                .eq(GsAttachment::getSheetId, sheet.getSheetId())
                .eq(GsAttachment::getQuestionKey, q.key)
                .in(GsAttachment::getStatus, LIVE));
            int max = GsAttachmentRules.maxCount(q.extra.get("max"));
            if (live >= max) {
                throw new ServiceException("该题最多上传 " + max + " 个附件");
            }
            long id = IdWorker.getId();
            int partCount = (int) ((bo.getFileSize() + GsAttachmentRules.PART_SIZE - 1) / GsAttachmentRules.PART_SIZE);
            // 路径只含编号和固定文件名，不用用户给的文件名
            String key = "gs/" + ctx.task().getTenantId() + "/" + ctx.task().getTaskId() + "/" + id + "/file." + ext;
            String uploadId = store.initiate(key, bo.getContentType().trim());
            GsAttachment a = new GsAttachment();
            a.setAttachmentId(id);
            a.setTenantId(ctx.task().getTenantId());
            a.setSheetId(sheet.getSheetId());
            a.setTaskId(ctx.task().getTaskId());
            a.setVisitorId(ctx.visitorId());
            a.setQuestionKey(q.key);
            a.setFileName(bo.getFileName().trim());
            a.setContentType(bo.getContentType().trim());
            a.setFileSize(bo.getFileSize());
            a.setPartSize(GsAttachmentRules.PART_SIZE);
            a.setPartCount(partCount);
            a.setObjectKey(key);
            a.setUploadId(uploadId);
            a.setStore(store.mode());
            a.setStatus(GsAttachmentStatus.UPLOADING);
            try {
                attachmentMapper.insert(a);
            } catch (RuntimeException e) {
                abortQuietly(key, uploadId);
                throw e;
            }
            GsAttachmentInitVo vo = new GsAttachmentInitVo();
            vo.setAttachmentId(id);
            vo.setPartSize(GsAttachmentRules.PART_SIZE);
            vo.setPartCount(partCount);
            return vo;
        });
    }

    /**
     * 附件状态与已传分片号，用于断点续传
     */
    public GsAttachmentStateVo state(Long attachmentId) {
        GsAttachment a = requireOwned(attachmentId);
        requireCurrentAttachment(a);
        GsAttachmentStateVo vo = new GsAttachmentStateVo();
        vo.setAttachmentId(a.getAttachmentId());
        vo.setQuestionKey(a.getQuestionKey());
        vo.setFileName(a.getFileName());
        vo.setFileSize(a.getFileSize());
        vo.setContentType(a.getContentType());
        vo.setPartSize(a.getPartSize());
        vo.setPartCount(a.getPartCount());
        vo.setStatus(a.getStatus());
        if (GsAttachmentStatus.UPLOADING.equals(a.getStatus())) {
            vo.setUploadedParts(store.listParts(a.getObjectKey(), a.getUploadId()).stream()
                .map(GsObjectStore.StoredPart::partNumber).toList());
        } else if (GsAttachmentStatus.MERGING.equals(a.getStatus())) {
            vo.setUploadedParts(toUploadingVo(a).getUploadedParts());
        }
        return vo;
    }

    /**
     * 取分片上传地址。S3 为预签名绝对地址；local 模式为服务内相对地址
     */
    public List<GsPartUrlVo> partUrls(Long attachmentId, GsAttachmentPartUrlsBo bo) {
        GsAttachment a = requireWritableUploading(attachmentId);
        List<GsPartUrlVo> urls = new ArrayList<>();
        if (bo.getPartNumbers().stream().anyMatch(java.util.Objects::isNull)) {
            throw new ServiceException("分片号不能为空");
        }
        for (Integer n : bo.getPartNumbers().stream().distinct().sorted().toList()) {
            if (n < 1 || n > a.getPartCount()) {
                throw new ServiceException("分片号超出范围（1 到 " + a.getPartCount() + "）");
            }
            String url = store.presignPart(a.getObjectKey(), a.getUploadId(), n, PART_URL_TTL);
            GsPartUrlVo vo = new GsPartUrlVo();
            vo.setPartNumber(n);
            vo.setUrl(url != null ? url : "/gs/m/attachments/" + a.getAttachmentId() + "/parts/" + n);
            urls.add(vo);
        }
        return urls;
    }

    /**
     * 合并分片并校验文件头，分三步，存储端的合并与读文件头不在数据库事务里：
     * <ol>
     * <li>锁内只校验状态与分片清单（缺分片时报错并列出缺的分片号），把附件置为 merging 后提交；</li>
     * <li>事务外调用存储合并、读文件头（对象已存在则跳过合并，所以 merging 状态下重试可以恢复）；</li>
     * <li>重新锁定任务、复核当前题，带 status = merging 条件收尾为 saved；文件头不符则删除对象、标为 cleared 并报错。</li>
     * </ol>
     */
    public GsAttachmentVo complete(Long attachmentId, GsAttachmentCompleteBo bo) {
        GsAttachment owned = requireOwned(attachmentId);
        GsAttachment prepared = access.write(owned.getTaskId(), ctx -> {
            GsAttachment a = reload(attachmentId, ctx.visitorId());
            requireCurrentAttachment(ctx.task(), a);
            if (GsAttachmentStatus.SAVED.equals(a.getStatus())) {
                return a;
            }
            if (!GsAttachmentStatus.UPLOADING.equals(a.getStatus()) && !GsAttachmentStatus.MERGING.equals(a.getStatus())) {
                throw new ServiceException("附件已被清除，请重新上传");
            }
            if (GsAttachmentStatus.UPLOADING.equals(a.getStatus())) {
                validatedParts(a);
                attachmentMapper.update(null, new LambdaUpdateWrapper<GsAttachment>()
                    .eq(GsAttachment::getAttachmentId, a.getAttachmentId())
                    .eq(GsAttachment::getStatus, GsAttachmentStatus.UPLOADING)
                    .set(GsAttachment::getStatus, GsAttachmentStatus.MERGING));
                a.setStatus(GsAttachmentStatus.MERGING);
            }
            return a;
        });
        if (GsAttachmentStatus.SAVED.equals(prepared.getStatus())) {
            return toVo(prepared);
        }
        // 事务外：合并（对象已存在则跳过）并读文件头
        if (!store.exists(prepared.getObjectKey())) {
            List<GsObjectStore.StoredPart> parts = validatedParts(prepared);
            if (parts != null) {
                try {
                    store.complete(prepared.getObjectKey(), prepared.getUploadId(), parts);
                } catch (RuntimeException e) {
                    // 并发重试时另一次已合并完成：对象已存在就继续，否则抛出
                    if (!store.exists(prepared.getObjectKey())) {
                        throw e;
                    }
                }
            }
        }
        String ext = GsAttachmentRules.extension(prepared.getFileName());
        byte[] head = store.readHead(prepared.getObjectKey(), GsAttachmentRules.HEAD_LENGTH);
        boolean ok = GsAttachmentRules.matchesHeader(ext, head);
        if (!ok) {
            store.delete(prepared.getObjectKey());
        }
        String target = ok ? GsAttachmentStatus.SAVED : GsAttachmentStatus.CLEARED;
        GsAttachment result = access.write(owned.getTaskId(), ctx -> {
            requireCurrentAttachment(ctx.task(), prepared);
            int rows = attachmentMapper.update(null, new LambdaUpdateWrapper<GsAttachment>()
                .eq(GsAttachment::getAttachmentId, prepared.getAttachmentId())
                .eq(GsAttachment::getStatus, GsAttachmentStatus.MERGING)
                .set(GsAttachment::getStatus, target)
                .set(ok, GsAttachment::getSavedTime, new Date()));
            if (rows == 0) {
                // 已被并发的另一次 complete 或删除收尾，按最新状态返回
                GsAttachment now = reload(attachmentId, ctx.visitorId());
                if (GsAttachmentStatus.SAVED.equals(now.getStatus())) {
                    return now;
                }
                throw new ServiceException("附件已被清除，请重新上传");
            }
            prepared.setStatus(target);
            return prepared;
        });
        if (GsAttachmentStatus.CLEARED.equals(result.getStatus())) {
            throw new ServiceException("文件内容与格式不符，已删除，请重新选择文件");
        }
        return toVo(result);
    }

    /**
     * 校验分片清单并返回存储端的分片（含 ETag）：分片不全时报错并列出缺的分片号，每片大小与总大小要与声明一致。
     * 合并后的对象已存在，或分片上传已不存在但对象已在（已合并过）时返回 null，表示不需要再合并
     */
    private List<GsObjectStore.StoredPart> validatedParts(GsAttachment a) {
        if (store.exists(a.getObjectKey())) {
            return null;
        }
        List<GsObjectStore.StoredPart> listed;
        try {
            listed = store.listParts(a.getObjectKey(), a.getUploadId());
        } catch (RuntimeException e) {
            if (store.isUploadGone(e)) {
                if (store.exists(a.getObjectKey())) {
                    return null;
                }
                throw new ServiceException("上传已失效，请重新上传");
            }
            throw e;
        }
        Set<Integer> have = listed.stream().map(GsObjectStore.StoredPart::partNumber).collect(Collectors.toSet());
        List<Integer> missing = new ArrayList<>();
        for (int n = 1; n <= a.getPartCount(); n++) {
            if (!have.contains(n)) {
                missing.add(n);
            }
        }
        if (!missing.isEmpty()) {
            throw new ServiceException("分片不全，缺少分片：" + missing);
        }
        long total = 0;
        for (GsObjectStore.StoredPart p : listed) {
            if (p.partNumber() > a.getPartCount()) {
                throw new ServiceException("存在多余的分片，请重新上传");
            }
            boolean last = p.partNumber() == a.getPartCount();
            long expected = last ? a.getFileSize() - (long) (a.getPartCount() - 1) * a.getPartSize() : a.getPartSize();
            if (p.size() != expected) {
                throw new ServiceException("分片 " + p.partNumber() + " 大小不对，请重传该分片");
            }
            total += p.size();
        }
        if (total != a.getFileSize()) {
            throw new ServiceException("文件大小与声明不一致，请重新上传");
        }
        return listed;
    }

    /**
     * 删除附件：上传中则放弃分片，已保存则删除对象；记录标为已清除
     */
    public void delete(Long attachmentId) {
        GsAttachment owned = requireOwned(attachmentId);
        access.write(owned.getTaskId(), ctx -> {
            GsAttachment a = reload(attachmentId, ctx.visitorId());
            requireCurrentAttachment(ctx.task(), a);
            if (!LIVE.contains(a.getStatus())) {
                return null;
            }
            boolean keepOriginal = GsAttachmentStatus.SAVED.equals(a.getStatus()) && submissions.references(a);
            int updated = attachmentMapper.update(null, new LambdaUpdateWrapper<GsAttachment>()
                .eq(GsAttachment::getAttachmentId, a.getAttachmentId())
                .eq(GsAttachment::getStatus, a.getStatus())
                .set(GsAttachment::getStatus, keepOriginal ? GsAttachmentStatus.ARCHIVED : GsAttachmentStatus.CLEARED));
            if (updated == 0 || keepOriginal) {
                return null;
            }
            try {
                if (GsAttachmentStatus.UPLOADING.equals(a.getStatus())) {
                    store.abort(a.getObjectKey(), a.getUploadId());
                } else {
                    // saved 或 merging：对象可能已存在，删掉；merging 时分片上传若还在则一并放弃
                    store.delete(a.getObjectKey());
                    if (GsAttachmentStatus.MERGING.equals(a.getStatus())) {
                        abortQuietly(a.getObjectKey(), a.getUploadId());
                    }
                }
            } catch (RuntimeException e) {
                // 存储端清理失败不挡删除，残留文件由存储端生命周期规则清理
                log.warn("附件 {} 存储端清理失败：{}", a.getAttachmentId(), e.getMessage());
            }
            return null;
        });
    }

    /** 补正后被跳过的题退出当前答卷。保留原件供历史提交查阅，由交卷或锁题事务在任务锁内调用。 */
    public void archiveSkipped(GsAnswerSheet sheet, Set<String> skipped) {
        if (skipped.isEmpty()) {
            return;
        }
        archiveSkipped(sheet, skipped, GsAttachmentStatus.SAVED, GsAttachmentStatus.ARCHIVED);
        archiveSkipped(sheet, skipped, GsAttachmentStatus.CLEARED, GsAttachmentStatus.ARCHIVED_CLEARED);
    }

    private void archiveSkipped(GsAnswerSheet sheet, Set<String> skipped, String source, String target) {
        attachmentMapper.update(null, new LambdaUpdateWrapper<GsAttachment>()
            .eq(GsAttachment::getSheetId, sheet.getSheetId())
            .eq(GsAttachment::getVisitorId, sheet.getVisitorId())
            .in(GsAttachment::getQuestionKey, skipped)
            .eq(GsAttachment::getStatus, source)
            .set(GsAttachment::getStatus, target));
    }

    /**
     * 答卷里展示的附件。status 为 saved 才带预览地址
     */
    public GsAttachmentVo toVo(GsAttachment a) {
        GsAttachmentVo vo = new GsAttachmentVo();
        vo.setAttachmentId(a.getAttachmentId());
        vo.setFileName(a.getFileName());
        vo.setFileSize(a.getFileSize());
        vo.setContentType(a.getContentType());
        vo.setStatus(a.getStatus());
        if (GsAttachmentStatus.SAVED.equals(a.getStatus())) {
            // 访问员的旧链接也要按访问时的任务状态检查，不能直接交出存储签名。
            vo.setPreviewUrl("/gs/m/attachments/" + a.getAttachmentId() + "/content");
        }
        return vo;
    }

    /**
     * 答卷里上传中的附件：带已传分片号供续传。合并中的附件分片已齐全；存储端查询失败时按空列表返回
     */
    public GsAttachmentUploadingVo toUploadingVo(GsAttachment a) {
        GsAttachmentUploadingVo vo = new GsAttachmentUploadingVo();
        vo.setAttachmentId(a.getAttachmentId());
        vo.setFileName(a.getFileName());
        vo.setFileSize(a.getFileSize());
        vo.setContentType(a.getContentType());
        vo.setStatus(a.getStatus());
        vo.setPartCount(a.getPartCount());
        List<Integer> parts = new ArrayList<>();
        if (GsAttachmentStatus.MERGING.equals(a.getStatus())) {
            for (int n = 1; n <= a.getPartCount(); n++) {
                parts.add(n);
            }
        } else if (store.mode().equals(a.getStore())) {
            try {
                store.listParts(a.getObjectKey(), a.getUploadId()).forEach(p -> parts.add(p.partNumber()));
            } catch (RuntimeException e) {
                log.warn("附件 {} 查询已传分片失败：{}", a.getAttachmentId(), e.getMessage());
            }
        }
        vo.setUploadedParts(parts);
        return vo;
    }

    /** 每次预览都检查附件归属、当前承接人和当前题。 */
    public GsAttachment requirePreview(Long attachmentId) {
        GsAttachment file = requireOwned(attachmentId);
        requireCurrentAttachment(file);
        if (!GsAttachmentStatus.SAVED.equals(file.getStatus()) || !store.mode().equals(file.getStore())) {
            throw new ServiceException("附件不存在");
        }
        return file;
    }

    /** 本人的附件（跨租户查询，带本人条件），不是本人的按不存在处理。 */
    public GsAttachment requireOwned(Long attachmentId) {
        GsAttachment a = VisitorScope.oneOwned(attachmentMapper,
            new LambdaQueryWrapper<GsAttachment>().eq(GsAttachment::getAttachmentId, attachmentId),
            GsAttachment::getVisitorId);
        if (a == null) {
            throw new ServiceException("附件不存在");
        }
        return a;
    }

    /**
     * 本人的、上传中的附件，且任务与答卷可写（不加锁，用于取分片地址和本地分片上传）
     */
    public GsAttachment requireWritableUploading(Long attachmentId) {
        GsAttachment a = requireOwned(attachmentId);
        requireCurrentAttachment(a);
        if (!GsAttachmentStatus.UPLOADING.equals(a.getStatus())) {
            throw new ServiceException(GsAttachmentStatus.MERGING.equals(a.getStatus())
                ? "附件正在合并，请稍后再试" : "附件不在上传中");
        }
        if (!store.mode().equals(a.getStore())) {
            throw new ServiceException("存储方式已变更，请重新上传");
        }
        return a;
    }

    private GsAttachment reload(Long attachmentId, Long visitorId) {
        GsAttachment a = attachmentMapper.selectOne(new LambdaQueryWrapper<GsAttachment>()
            .eq(GsAttachment::getAttachmentId, attachmentId).eq(GsAttachment::getVisitorId, visitorId), false);
        if (a == null) {
            throw new ServiceException("附件不存在");
        }
        return a;
    }

    private void requireCurrentAttachment(GsAttachment a) {
        GsTask task = access.requireOwnedTask(a.getTaskId());
        GsAppTaskAccess.requireContentReadable(task);
        access.read(task, () -> {
            requireCurrentAttachment(task, a);
            return null;
        });
    }

    private void requireCurrentAttachment(GsTask task, GsAttachment a) {
        GsAnswerSheet sheet = access.findSheet(task.getTaskId(), a.getVisitorId());
        if (sheet == null || !sheet.getSheetId().equals(a.getSheetId())) {
            throw new ServiceException("附件不存在");
        }
        GsAppTaskAccess.requireWritableSheet(sheet);
        access.requireCurrentQuestion(task, sheet, a.getQuestionKey());
    }

    private void abortQuietly(String key, String uploadId) {
        try {
            store.abort(key, uploadId);
        } catch (RuntimeException e) {
            log.warn("放弃分片上传失败：{}", e.getMessage());
        }
    }
}
