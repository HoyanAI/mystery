package org.dromara.gs.review.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.GsRetentionRules;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.store.GsLocalObjectStore;
import org.dromara.gs.common.GsStaffGuard;
import org.dromara.gs.common.GsTenantGuard;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * 审核端附件预览：仅本地存储模式（{@code gs.storage.mode=local}，开发测试）注册。
 * S3 模式下详情里直接给预签名地址，不需要这个接口。按当前租户查附件，别的租户的附件按不存在处理
 *
 * @author jin
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/review/attachments")
@ConditionalOnProperty(name = "gs.storage.mode", havingValue = "local")
public class GsReviewAttachmentController {

    private final GsAttachmentMapper attachmentMapper;
    private final GsLocalObjectStore localStore;

    /**
     * 附件内容（图片、音视频预览）
     *
     * @param id 附件编号
     */
    @SaCheckPermission("gs:review:query")
    @GetMapping("/{id}/content")
    public ResponseEntity<Resource> content(@PathVariable Long id) {
        GsTenantGuard.requireBrandTenant();
        GsAttachment a = attachmentMapper.selectOne(new LambdaQueryWrapper<GsAttachment>()
            .eq(GsAttachment::getAttachmentId, id), false);
        if (a != null && (GsAttachmentStatus.ARCHIVED.equals(a.getStatus()) || GsAttachmentStatus.ARCHIVED_CLEARED.equals(a.getStatus()))) {
            GsStaffGuard.requireInternalStaff();
        }
        if (a != null && (GsAttachmentStatus.CLEARED.equals(a.getStatus()) || GsAttachmentStatus.ARCHIVED_CLEARED.equals(a.getStatus()))) {
            throw new ServiceException(GsRetentionRules.CLEARED_MESSAGE);
        }
        if (a == null || (!GsAttachmentStatus.SAVED.equals(a.getStatus()) && !GsAttachmentStatus.ARCHIVED.equals(a.getStatus()))
            || !GsAttachmentStatus.STORE_LOCAL.equals(a.getStore())) {
            throw new ServiceException("附件不存在");
        }
        Path file = localStore.existingObject(a.getObjectKey());
        if (file == null) {
            throw new ServiceException("附件文件不存在");
        }
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(a.getContentType()))
            .header("X-Content-Type-Options", "nosniff")
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                .filename(a.getFileName(), StandardCharsets.UTF_8).build().toString())
            .body(new FileSystemResource(file));
    }
}
