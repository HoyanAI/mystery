package org.dromara.gs.review.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.store.GsLocalObjectStore;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.dictation.domain.GsDictation;
import org.dromara.gs.dictation.mapper.GsDictationMapper;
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

import java.nio.file.Path;

/**
 * 审核端口述录音播放：仅本地存储模式（{@code gs.storage.mode=local}，开发测试）注册。
 * S3 模式下详情里直接给预签名地址。按当前租户查记录，别的租户的记录按不存在处理
 *
 * @author jin
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/review/dictations")
@ConditionalOnProperty(name = "gs.storage.mode", havingValue = "local")
public class GsReviewDictationController {

    private final GsDictationMapper dictationMapper;
    private final GsLocalObjectStore localStore;

    /**
     * 录音内容
     *
     * @param id 口述编号
     */
    @SaCheckPermission("gs:review:query")
    @GetMapping("/{id}/content")
    public ResponseEntity<Resource> content(@PathVariable Long id) {
        GsTenantGuard.requireBrandTenant();
        GsDictation d = dictationMapper.selectOne(new LambdaQueryWrapper<GsDictation>()
            .eq(GsDictation::getDictationId, id), false);
        if (d != null && org.dromara.gs.dictation.GsDictationStatus.CLEARED.equals(d.getStatus())) {
            throw new ServiceException(org.dromara.gs.attachment.GsRetentionRules.CLEARED_MESSAGE);
        }
        if (d == null || !GsAttachmentStatus.STORE_LOCAL.equals(d.getStore())) {
            throw new ServiceException("录音不存在");
        }
        Path file = localStore.existingObject(d.getObjectKey());
        if (file == null) {
            throw new ServiceException("录音文件不存在");
        }
        String ext = d.getObjectKey().substring(d.getObjectKey().lastIndexOf('.') + 1);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(d.getContentType()))
            .header("X-Content-Type-Options", "nosniff")
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                .filename("dictation-" + d.getDictationId() + "." + ext).build().toString())
            .body(new FileSystemResource(file));
    }
}
