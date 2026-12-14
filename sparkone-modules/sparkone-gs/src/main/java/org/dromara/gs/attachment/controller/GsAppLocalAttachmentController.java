package org.dromara.gs.attachment.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.service.GsAppTaskAccess;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.service.GsAttachmentService;
import org.dromara.gs.attachment.store.GsLocalObjectStore;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

/**
 * 访问员端：本地存储模式（仅开发测试，{@code gs.storage.mode=local}）下承接分片上传与预览的接口。
 * 生产用 s3 时本类不注册，分片直传对象存储。
 * <p>
 * 分片 PUT 的请求体是原始字节（Content-Type 建议 application/octet-stream）：这里直接读输入流并限制最大字节数，
 * 不调用 getParameter，不会触发 multipart 解析；RepeatableFilter 只包装 JSON 请求、XSS 过滤只处理 JSON 与参数，
 * multipart 上限（PayloadTooLargeFilter 接的那类异常）也不作用于非 multipart 请求，所以 8 MB 的 PUT 不需要放宽任何全局限制。
 *
 * @author jin
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/attachments")
@ConditionalOnProperty(name = "gs.storage.mode", havingValue = "local")
public class GsAppLocalAttachmentController {

    private final GsAttachmentService attachmentService;
    private final GsLocalObjectStore localStore;
    private final GsAppTaskAccess access;

    /**
     * 上传一个分片。要求附件属于本人且为 uploading，分片号在范围内，单片不超过分片大小。
     * 返回 ETag 响应头，并在 data.etag 里带同一个值
     */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PutMapping("/{id}/parts/{n}")
    public ResponseEntity<R<Map<String, String>>> putPart(@PathVariable Long id, @PathVariable int n,
                                                          HttpServletRequest request) throws IOException {
        GsAttachment a = attachmentService.requireWritableUploading(id);
        if (n < 1 || n > a.getPartCount()) {
            throw new ServiceException("分片号超出范围（1 到 " + a.getPartCount() + "）");
        }
        long declared = request.getContentLengthLong();
        if (declared > a.getPartSize()) {
            throw new ServiceException("分片超过大小上限");
        }
        String etag = localStore.putPart(a.getUploadId(), n, request.getInputStream(), a.getPartSize());
        return ResponseEntity.ok().header(HttpHeaders.ETAG, "\"" + etag + "\"").body(R.ok(Map.of("etag", etag)));
    }

    /**
     * 预览内容（local 模式的短时预览地址）。要求附件属于本人且已保存
     */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/{id}/content")
    public ResponseEntity<Resource> content(@PathVariable Long id) {
        GsAttachment a = attachmentService.requireOwned(id);
        // 任务已不属于本人（被撤回等）时不再提供内容
        access.requireOwnedTask(a.getTaskId());
        if (!GsAttachmentStatus.SAVED.equals(a.getStatus()) || !GsAttachmentStatus.STORE_LOCAL.equals(a.getStore())) {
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
