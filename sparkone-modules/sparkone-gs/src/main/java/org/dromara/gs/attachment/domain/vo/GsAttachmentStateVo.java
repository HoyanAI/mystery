package org.dromara.gs.attachment.domain.vo;

import lombok.Data;

import java.util.List;

/**
 * 附件状态与已传分片（断点续传用）
 *
 * @author jin
 */
@Data
public class GsAttachmentStateVo {
    private Long attachmentId;
    private String questionKey;
    private String fileName;
    private Long fileSize;
    private String contentType;
    private Integer partSize;
    private Integer partCount;
    /** uploading、saved、cleared */
    private String status;
    /** 已传分片号（仅 uploading 时有值） */
    private List<Integer> uploadedParts;
}
