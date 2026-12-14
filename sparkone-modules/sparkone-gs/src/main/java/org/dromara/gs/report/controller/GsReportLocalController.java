package org.dromara.gs.report.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.store.GsLocalObjectStore;
import org.dromara.gs.report.GsReportFileRules;
import org.dromara.gs.report.domain.GsReportFileVersion;
import org.dromara.gs.report.service.GsReportFileService;
import org.dromara.gs.report.service.GsReportService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * 报告文件内容：仅本地存储模式（{@code gs.storage.mode=local}，开发测试）注册。
 * S3 模式下地址接口直接返回预签名地址，不需要这两个接口。权限校验与地址接口完全一致
 * （门店范围、已放行、题目对客户可见、录音与附件开关、上传报告只看已发布的当前版本）
 *
 * @author jin
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/report")
@ConditionalOnProperty(name = "gs.storage.mode", havingValue = "local")
public class GsReportLocalController {

    private final GsReportService reportService;
    private final GsReportFileService fileService;
    private final GsLocalObjectStore localStore;

    /**
     * 附件内容
     *
     * @param id 附件编号
     */
    @SaCheckPermission("gs:report:query")
    @GetMapping("/attachments/{id}/content")
    public ResponseEntity<Resource> attachment(@PathVariable Long id) {
        GsAttachment a = reportService.requireAccessibleAttachment(id);
        if (!GsAttachmentStatus.STORE_LOCAL.equals(a.getStore())) {
            throw new ServiceException("附件文件暂不可用");
        }
        return respond(a.getObjectKey(), a.getContentType(), a.getFileName(), ContentDisposition.inline());
    }

    /**
     * 上传报告内容。PDF 内嵌，其他格式下载
     *
     * @param fileId    报告文件编号
     * @param versionNo 版本号，客户只能取当前版本
     */
    @SaCheckPermission("gs:report:query")
    @GetMapping("/files/{fileId}/content")
    public ResponseEntity<Resource> file(@PathVariable Long fileId, @RequestParam(required = false) Integer versionNo) {
        GsReportFileVersion v = fileService.requireAccessibleVersion(fileId, versionNo);
        if (!GsAttachmentStatus.STORE_LOCAL.equals(v.getStore())) {
            throw new ServiceException("报告文件暂不可用");
        }
        ContentDisposition.Builder disposition = GsReportFileRules.previewable(v.getContentType())
            ? ContentDisposition.inline() : ContentDisposition.attachment();
        return respond(v.getObjectKey(), v.getContentType(), v.getFileName(), disposition);
    }

    private ResponseEntity<Resource> respond(String objectKey, String contentType, String fileName,
                                             ContentDisposition.Builder disposition) {
        Path file = localStore.existingObject(objectKey);
        if (file == null) {
            throw new ServiceException("文件不存在");
        }
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(contentType))
            .header("X-Content-Type-Options", "nosniff")
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.filename(fileName, StandardCharsets.UTF_8).build().toString())
            .body(new FileSystemResource(file));
    }
}
