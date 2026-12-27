package org.dromara.gs.exam;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.attachment.GsAttachmentRules;

/**
 * 培训材料的格式与大小规则（纯 Java）。只支持 PDF 和 MP4，格式识别复用附件规则
 *
 * @author jin
 */
public final class GsExamMaterialRules {

    public static final String PDF = "pdf";
    public static final String VIDEO = "video";
    public static final String UPLOADING = "uploading";
    public static final String SAVED = "saved";
    public static final String INVALID = "invalid";

    static final long MAX_PDF_SIZE = 100L * 1024 * 1024;
    static final long MAX_VIDEO_SIZE = 1024L * 1024 * 1024;
    /** 一份试卷最多挂的材料数 */
    public static final int MAX_COUNT = 10;

    private GsExamMaterialRules() {
    }

    /** 由文件名判断材料类型 */
    public static String kindOf(String fileName) {
        String ext = fileName == null ? null : GsAttachmentRules.extension(fileName);
        if ("pdf".equals(ext)) {
            return PDF;
        }
        if ("mp4".equals(ext)) {
            return VIDEO;
        }
        throw new ServiceException("培训材料只支持 PDF 和 MP4 视频");
    }

    /** 校验文件名、内容类型和大小，返回规范扩展名 */
    public static String validate(String fileName, String contentType, Long size) {
        boolean pdf = PDF.equals(kindOf(fileName));
        String ext = GsAttachmentRules.validateInit(pdf ? "document" : "video", null, fileName, contentType, size);
        if (pdf && size > MAX_PDF_SIZE) {
            throw new ServiceException("PDF 不能超过 100 MB");
        }
        if (!pdf && size > MAX_VIDEO_SIZE) {
            throw new ServiceException("视频不能超过 1 GB");
        }
        return ext;
    }
}
