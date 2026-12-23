package org.dromara.gs.attachment.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.service.GsAttachmentService;
import org.dromara.gs.attachment.store.GsS3ObjectStore;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** 访问员预览私有对象，每次访问均重新校验任务，不向手机暴露存储签名。 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/attachments")
@ConditionalOnProperty(name = "gs.storage.mode", havingValue = "s3", matchIfMissing = true)
public class GsAppS3AttachmentController {

    private final GsAttachmentService attachmentService;
    private final GsS3ObjectStore store;

    /** 已保存且任务尚未放行的本人附件。 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/{id}/content")
    public void content(@PathVariable Long id, HttpServletResponse response) throws IOException {
        GsAttachment file = attachmentService.requirePreview(id);
        response.setContentType(file.getContentType());
        response.setContentLengthLong(file.getFileSize());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
            .filename(file.getFileName(), StandardCharsets.UTF_8).build().toString());
        store.download(file.getObjectKey(), response.getOutputStream());
    }
}
