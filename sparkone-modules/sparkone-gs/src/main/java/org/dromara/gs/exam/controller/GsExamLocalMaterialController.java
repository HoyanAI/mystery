package org.dromara.gs.exam.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.attachment.store.GsLocalObjectStore;
import org.dromara.gs.exam.GsExamSpace;
import org.dromara.gs.exam.domain.GsExamMaterial;
import org.dromara.gs.exam.service.GsExamMaterialService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

/**
 * 培训材料的分片上传与预览：仅本地存储模式（{@code gs.storage.mode=local}，开发测试）注册。
 * S3 模式下分片直传对象存储、预览用预签名地址，不需要这两个接口
 *
 * @author jin
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/exam/{scope}/materials/{materialId}")
@ConditionalOnProperty(name = "gs.storage.mode", havingValue = "local")
public class GsExamLocalMaterialController {

    private final GsExamMaterialService materialService;
    private final GsLocalObjectStore localStore;

    /**
     * 上传一个分片，请求体是原始字节
     */
    @SaCheckPermission(value = {"gs:exam:edit", "gs:examGlobal:edit"}, mode = SaMode.OR)
    @PutMapping("/parts/{n}")
    public ResponseEntity<R<Map<String, String>>> putPart(@PathVariable String scope, @PathVariable Long materialId,
                                                          @PathVariable int n, HttpServletRequest request) throws IOException {
        GsExamMaterial m = materialService.requireWritablePart(GsExamSpace.of(scope), materialId, n);
        if (request.getContentLengthLong() > m.getPartSize()) {
            throw new ServiceException("分片超过大小上限");
        }
        String etag = localStore.putPart(m.getUploadId(), n, request.getInputStream(), m.getPartSize());
        return ResponseEntity.ok().header(HttpHeaders.ETAG, "\"" + etag + "\"").body(R.ok(Map.of("etag", etag)));
    }

    /**
     * 材料内容。返回 Resource，视频拖动进度时的分段请求由 Spring 处理
     */
    @SaCheckPermission(value = {"gs:exam:list", "gs:examGlobal:list"}, mode = SaMode.OR)
    @GetMapping("/content")
    public ResponseEntity<Resource> content(@PathVariable String scope, @PathVariable Long materialId) {
        return serve(localStore, materialService.requireViewable(GsExamSpace.of(scope), materialId));
    }

    static ResponseEntity<Resource> serve(GsLocalObjectStore localStore, GsExamMaterial m) {
        Path file = localStore.existingObject(m.getObjectKey());
        if (file == null) {
            throw new ServiceException("培训材料文件不存在");
        }
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
            .contentType(MediaType.parseMediaType(m.getContentType()))
            .header("X-Content-Type-Options", "nosniff")
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                .filename(m.getFileName(), StandardCharsets.UTF_8).build().toString())
            .body(new FileSystemResource(file));
    }
}
