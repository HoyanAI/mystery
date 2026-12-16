package org.dromara.gs.attachment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.GsRetentionRules;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.dictation.GsDictationStatus;
import org.dromara.gs.dictation.domain.GsDictation;
import org.dromara.gs.dictation.mapper.GsDictationMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.function.Supplier;

/**
 * 附件保存期限清理：任务已放行或已取消、且距放行或取消满保存期限（{@code gs.attachment.retention-months}，默认 6 个月）
 * 的已保存附件与完成、失败的口述录音（转写中的不动），先带状态条件更新为已清理并记清理时间，再删除存储对象。
 * 删除失败只记日志（记录已是已清理，残留对象由存储端生命周期规则兜底）。
 * 放行时间取 {@code gs_task.released_time}，取消的任务没有专门时间，取最后更新时间。
 * 定时任务与开发环境的手工触发接口共用本服务，处理所有租户
 *
 * @author jin
 */
@Slf4j
@Service
public class GsRetentionCleanupService {

    /** 单次单类最多清理的条数，剩余的留给下一轮 */
    static final int BATCH_LIMIT = 2000;
    /** 一次调用里最多连续取几批，防止异常数据下空转 */
    static final int MAX_BATCHES = 20;

    private static final String EXPIRED_TASK = "task_id in (select t.task_id from gs_task t where t.tenant_id = %s.tenant_id"
        + " and t.status in ('released', 'cancelled') and coalesce(t.released_time, t.update_time) <= {0})";

    private final GsAttachmentMapper attachmentMapper;
    private final GsDictationMapper dictationMapper;
    private final GsObjectStore store;
    private final int retentionMonths;

    public GsRetentionCleanupService(GsAttachmentMapper attachmentMapper, GsDictationMapper dictationMapper,
                                     GsObjectStore store,
                                     @Value("${gs.attachment.retention-months:6}") Integer retentionMonths) {
        this.attachmentMapper = attachmentMapper;
        this.dictationMapper = dictationMapper;
        this.store = store;
        this.retentionMonths = GsRetentionRules.monthsOrDefault(retentionMonths);
    }

    /** 按配置的保存月数清理 */
    public int clearExpired() {
        return clearExpired(GsRetentionRules.cutoffByMonths(new Date(), retentionMonths));
    }

    /** 开发测试：按天数覆盖保存期限 */
    public int clearExpiredByDays(int days) {
        return clearExpired(GsRetentionRules.cutoffByDays(new Date(), days));
    }

    /**
     * 清理所有租户中任务在 cutoff 或更早放行或取消的附件与口述录音。忽略租户只读查出，再逐条在所属租户里条件更新
     *
     * @return 清理的附件数加口述数
     */
    int clearExpired(Date cutoff) {
        int cleared = 0;
        for (int i = 0; i < MAX_BATCHES; i++) {
            Supplier<List<GsAttachment>> query = () -> attachmentMapper.selectList(new LambdaQueryWrapper<GsAttachment>()
                .in(GsAttachment::getStatus, GsAttachmentStatus.SAVED, GsAttachmentStatus.ARCHIVED)
                .apply(EXPIRED_TASK.formatted("gs_attachment"), cutoff)
                .orderByAsc(GsAttachment::getAttachmentId).last("limit " + BATCH_LIMIT));
            List<GsAttachment> found = TenantHelper.ignore(query);
            int done = 0;
            for (GsAttachment a : found) {
                try {
                    Integer n = TenantHelper.dynamic(a.getTenantId(), () -> clearAttachment(a));
                    done += n == null ? 0 : n;
                } catch (RuntimeException e) {
                    log.warn("[gsRetention] 清理附件 {} 失败：{}", a.getAttachmentId(), e.getMessage());
                }
            }
            cleared += done;
            if (found.size() < BATCH_LIMIT || done == 0) {
                break;
            }
        }
        for (int i = 0; i < MAX_BATCHES; i++) {
            Supplier<List<GsDictation>> query = () -> dictationMapper.selectList(new LambdaQueryWrapper<GsDictation>()
                .in(GsDictation::getStatus, GsDictationStatus.DONE, GsDictationStatus.FAILED)
                .apply(EXPIRED_TASK.formatted("gs_dictation"), cutoff)
                .orderByAsc(GsDictation::getDictationId).last("limit " + BATCH_LIMIT));
            List<GsDictation> found = TenantHelper.ignore(query);
            int done = 0;
            for (GsDictation d : found) {
                try {
                    Integer n = TenantHelper.dynamic(d.getTenantId(), () -> clearDictation(d));
                    done += n == null ? 0 : n;
                } catch (RuntimeException e) {
                    log.warn("[gsRetention] 清理口述 {} 失败：{}", d.getDictationId(), e.getMessage());
                }
            }
            cleared += done;
            if (found.size() < BATCH_LIMIT || done == 0) {
                break;
            }
        }
        return cleared;
    }

    private int clearAttachment(GsAttachment a) {
        String clearedStatus = GsAttachmentStatus.ARCHIVED.equals(a.getStatus())
            ? GsAttachmentStatus.ARCHIVED_CLEARED : GsAttachmentStatus.CLEARED;
        int rows = attachmentMapper.update(null, new LambdaUpdateWrapper<GsAttachment>()
            .eq(GsAttachment::getAttachmentId, a.getAttachmentId())
            .eq(GsAttachment::getStatus, a.getStatus())
            .set(GsAttachment::getStatus, clearedStatus)
            .set(GsAttachment::getClearedTime, new Date()));
        if (rows == 0) {
            return 0;
        }
        deleteObject(a.getStore(), a.getObjectKey(), "附件 " + a.getAttachmentId());
        return 1;
    }

    private int clearDictation(GsDictation d) {
        int rows = dictationMapper.update(null, new LambdaUpdateWrapper<GsDictation>()
            .eq(GsDictation::getDictationId, d.getDictationId())
            .in(GsDictation::getStatus, GsDictationStatus.DONE, GsDictationStatus.FAILED)
            .set(GsDictation::getStatus, GsDictationStatus.CLEARED)
            .set(GsDictation::getClearedTime, new Date()));
        if (rows == 0) {
            return 0;
        }
        deleteObject(d.getStore(), d.getObjectKey(), "口述 " + d.getDictationId());
        return 1;
    }

    /** 只删当前存储模式下的对象；记录里的存储与当前模式不一致时跳过（对象不在这里） */
    private void deleteObject(String recordStore, String key, String label) {
        if (!store.mode().equals(recordStore)) {
            return;
        }
        try {
            store.delete(key);
        } catch (RuntimeException e) {
            log.warn("[gsRetention] 删除{}的存储对象失败：{}", label, e.getMessage());
        }
    }
}
