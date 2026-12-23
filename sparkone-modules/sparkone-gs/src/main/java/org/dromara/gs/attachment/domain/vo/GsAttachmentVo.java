package org.dromara.gs.attachment.domain.vo;

import lombok.Data;

/**
 * 访问员端的附件（答卷里的附件）
 *
 * @author jin
 */
@Data
public class GsAttachmentVo {
    private Long attachmentId;
    private String fileName;
    private Long fileSize;
    private String contentType;
    /** uploading、saved */
    private String status;
    /** 仅 saved 返回，访问时须带访问员令牌并重新校验任务状态。 */
    private String previewUrl;
}
