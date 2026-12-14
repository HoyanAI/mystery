package org.dromara.gs.attachment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Date;
import java.util.List;
import java.util.function.Supplier;

/**
 * 清理没有完成的上传：放弃分片并把附件标为已清除。已保存的附件不动（留存备查）。
 * 定时任务与开发环境的手工触发接口共用本服务；撤回承接人时也调用 {@link #clearUploadingOf}
 *
 * @author jin
 */
@Slf4j
@Service
public class GsUploadCleanupService {

    /** 超过这个时长仍在上传中的附件会被清理 */
    public static final Duration STALE_AFTER = Duration.ofHours(72);
    /** 单次最多清理的条数，剩余的留给下一轮 */
    static final int BATCH_LIMIT = 2000;

    private final GsAttachmentMapper attachmentMapper;
    private final GsObjectStore store;

    public GsUploadCleanupService(GsAttachmentMapper attachmentMapper, GsObjectStore store) {
        this.attachmentMapper = attachmentMapper;
        this.store = store;
    }

    /**
     * 清理所有租户中超过 {@link #STALE_AFTER} 仍为上传中的附件
     *
     * @return 清理的附件数
     */
    public int clearStale() {
        return clearStale(STALE_AFTER);
    }

    /**
     * 清理所有租户中创建超过 olderThan 仍为上传中的附件。忽略租户只读查出，再逐条在所属租户里条件更新
     */
    public int clearStale(Duration olderThan) {
        Date before = new Date(System.currentTimeMillis() - olderThan.toMillis());
        Supplier<List<GsAttachment>> query = () -> attachmentMapper.selectList(new LambdaQueryWrapper<GsAttachment>()
            .eq(GsAttachment::getStatus, GsAttachmentStatus.UPLOADING)
            .lt(GsAttachment::getCreateTime, before)
            .orderByAsc(GsAttachment::getAttachmentId)
            .last("limit " + BATCH_LIMIT));
        List<GsAttachment> found = TenantHelper.ignore(query);
        int cleared = 0;
        for (GsAttachment a : found) {
            try {
                Integer n = TenantHelper.dynamic(a.getTenantId(), () -> clearOne(a));
                cleared += n == null ? 0 : n;
            } catch (RuntimeException e) {
                log.warn("[gsUploadCleanup] 清理附件 {} 失败：{}", a.getAttachmentId(), e.getMessage());
            }
        }
        return cleared;
    }

    /**
     * 清理某任务上某访问员的上传中附件（撤回承接人时调用）。必须在任务所属租户上下文中调用，保存的附件不动
     */
    public int clearUploadingOf(Long taskId, Long visitorId) {
        if (taskId == null || visitorId == null) {
            return 0;
        }
        int cleared = 0;
        for (GsAttachment a : attachmentMapper.selectList(new LambdaQueryWrapper<GsAttachment>()
            .eq(GsAttachment::getTaskId, taskId).eq(GsAttachment::getVisitorId, visitorId)
            .eq(GsAttachment::getStatus, GsAttachmentStatus.UPLOADING))) {
            cleared += clearOne(a);
        }
        return cleared;
    }

    /** 条件更新为已清除（只处理仍为上传中的），成功后再放弃分片；放弃失败只记日志，残留由存储端生命周期规则兜底 */
    private int clearOne(GsAttachment a) {
        int rows = attachmentMapper.update(null, new LambdaUpdateWrapper<GsAttachment>()
            .eq(GsAttachment::getAttachmentId, a.getAttachmentId())
            .eq(GsAttachment::getStatus, GsAttachmentStatus.UPLOADING)
            .set(GsAttachment::getStatus, GsAttachmentStatus.CLEARED));
        if (rows == 0) {
            return 0;
        }
        if (store.mode().equals(a.getStore())) {
            try {
                store.abort(a.getObjectKey(), a.getUploadId());
            } catch (RuntimeException e) {
                log.warn("[gsUploadCleanup] 放弃附件 {} 的分片失败：{}", a.getAttachmentId(), e.getMessage());
            }
        }
        return 1;
    }
}
