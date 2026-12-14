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
    /** 短时有效的预览地址，只有 saved 才有。以 / 开头的是服务内相对地址（local 模式，需带令牌），否则是预签名绝对地址 */
    private String previewUrl;
}
