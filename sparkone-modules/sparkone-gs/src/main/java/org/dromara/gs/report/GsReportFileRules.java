package org.dromara.gs.report;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.attachment.GsAttachmentRules;
import org.dromara.gs.task.GsTaskStatus;

import java.util.Map;

/**
 * 上传报告的规则（纯 Java）：格式、大小、文件头，以及发布、撤下的状态条件
 *
 * @author jin
 */
public final class GsReportFileRules {

    /** 单个文件上限：50 MB */
    public static final long MAX_FILE_SIZE = 50L * 1024 * 1024;
    /** 读文件头的字节数 */
    public static final int HEAD_LENGTH = 32;
    public static final int MAX_TITLE_LENGTH = 200;
    public static final String PDF = "application/pdf";

    /** 规范扩展名 -> 内容类型（以扩展名为准，不信任客户端上报的类型） */
    private static final Map<String, String> CONTENT_TYPES = Map.of(
        "pdf", PDF,
        "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "jpg", "image/jpeg",
        "png", "image/png");

    private GsReportFileRules() {
    }

    /**
     * 校验扩展名、大小与文件头，返回规范扩展名（jpeg 归为 jpg）
     */
    public static String validateFile(String fileName, long size, byte[] head) {
        if (size <= 0) {
            throw new ServiceException("文件不能为空");
        }
        if (size > MAX_FILE_SIZE) {
            throw new ServiceException("文件不能超过 50 MB");
        }
        String ext = fileName == null ? null : GsAttachmentRules.extension(fileName);
        if (ext == null || !CONTENT_TYPES.containsKey(ext)) {
            throw new ServiceException("文件格式不支持，仅支持：pdf、docx、xlsx、pptx、jpg、png");
        }
        if (!matchesHeader(ext, head)) {
            throw new ServiceException("文件内容与格式不一致");
        }
        return ext;
    }

    /** 规范扩展名对应的内容类型 */
    public static String contentTypeOf(String ext) {
        return CONTENT_TYPES.get(ext);
    }

    /** 标题：去掉首尾空白，不能为空，不超过 200 字 */
    public static String normalizeTitle(String title) {
        String t = title == null ? "" : title.trim();
        if (t.isEmpty()) {
            throw new ServiceException("标题不能为空");
        }
        if (t.length() > MAX_TITLE_LENGTH) {
            throw new ServiceException("标题不能超过 " + MAX_TITLE_LENGTH + " 个字");
        }
        return t;
    }

    /** PDF 返回内嵌预览地址，其他格式下载 */
    public static boolean previewable(String contentType) {
        return PDF.equals(contentType);
    }

    /**
     * 文件头是否与扩展名一致：pdf 为 %PDF；docx、xlsx、pptx 是 zip 容器（PK\3\4）；jpg 为 FFD8FF；png 为 89504E47
     */
    public static boolean matchesHeader(String ext, byte[] h) {
        if (ext == null || h == null) {
            return false;
        }
        return switch (ext) {
            case "pdf" -> GsAttachmentRules.matchesHeader("pdf", h);
            case "jpg" -> GsAttachmentRules.matchesHeader("jpg", h);
            case "png" -> GsAttachmentRules.matchesHeader("png", h);
            case "docx", "xlsx", "pptx" -> h.length >= 4 && h[0] == 0x50 && h[1] == 0x4B && h[2] == 0x03 && h[3] == 0x04;
            default -> false;
        };
    }

    /**
     * 发布条件：任务已放行，报告不是已发布状态，且至少有一个版本
     */
    public static void requirePublishable(String taskStatus, String fileStatus, Integer currentVersion) {
        if (!GsTaskStatus.RELEASED.equals(taskStatus)) {
            throw new ServiceException("任务放行后才能发布报告");
        }
        if (GsReportFileStatus.PUBLISHED.equals(fileStatus)) {
            throw new ServiceException("报告已发布");
        }
        if (currentVersion == null || currentVersion < 1) {
            throw new ServiceException("报告还没有上传文件");
        }
    }

    /** 撤下条件：只有已发布的才能撤下 */
    public static void requireWithdrawable(String fileStatus) {
        if (!GsReportFileStatus.PUBLISHED.equals(fileStatus)) {
            throw new ServiceException("只有已发布的报告才能撤下");
        }
    }

    /** 上传新版本后的状态：回到草稿，需要重新发布，避免未经确认的新稿直接对客户可见 */
    public static String statusAfterUpload() {
        return GsReportFileStatus.DRAFT;
    }

    /** 对象键：gs/{租户}/{任务}/report/{fileId}/{版本}.{扩展名}，只含编号和固定扩展名 */
    public static String objectKey(String tenantId, Long taskId, Long fileId, int versionNo, String ext) {
        return "gs/" + tenantId + "/" + taskId + "/report/" + fileId + "/" + versionNo + "." + ext;
    }
}
