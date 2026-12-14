package org.dromara.gs.attachment.domain.vo;

import lombok.Data;

/**
 * 初始化上传的结果
 *
 * @author jin
 */
@Data
public class GsAttachmentInitVo {
    private Long attachmentId;
    private Integer partSize;
    private Integer partCount;
}
