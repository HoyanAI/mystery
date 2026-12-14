package org.dromara.gs.attachment.domain.vo;

import lombok.Data;

import java.util.List;

/**
 * 答卷里上传中的附件（断点续传用）
 *
 * @author jin
 */
@Data
public class GsAttachmentUploadingVo {
    private Long attachmentId;
    private String fileName;
    private Long fileSize;
    private String contentType;
    /** uploading 或 merging（合并中，所有分片已传齐，重新调用 complete 即可） */
    private String status;
    /** 已传分片号 */
    private List<Integer> uploadedParts;
    private Integer partCount;
}
