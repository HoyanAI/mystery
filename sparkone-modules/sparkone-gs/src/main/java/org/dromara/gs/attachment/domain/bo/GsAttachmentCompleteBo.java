package org.dromara.gs.attachment.domain.bo;

import lombok.Data;

import java.util.List;

/**
 * 合并分片。服务端以存储里实际的分片清单（含 ETag）为准合并并检查分片号是否齐全，
 * 这里的 parts 可为空，etag 可为空字符串，不参与合并
 *
 * @author jin
 */
@Data
public class GsAttachmentCompleteBo {

    /** 客户端记录的分片，可空；仅供参考 */
    private List<Part> parts;

    @Data
    public static class Part {
        private Integer partNumber;
        private String etag;
    }
}
