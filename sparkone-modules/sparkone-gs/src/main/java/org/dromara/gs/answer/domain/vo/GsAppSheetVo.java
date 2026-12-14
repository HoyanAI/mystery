package org.dromara.gs.answer.domain.vo;

import lombok.Data;
import org.dromara.gs.attachment.domain.vo.GsAttachmentUploadingVo;
import org.dromara.gs.attachment.domain.vo.GsAttachmentVo;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 访问员端：本人的答卷。没有答卷时 sheetId 为空、status 为 draft
 *
 * @author jin
 */
@Data
public class GsAppSheetVo {
    private Long sheetId;
    private String status = "draft";
    private Integer submitCount = 0;
    private String returnReason;
    private String currentModule;
    /** 题目标识 -> 作答 */
    private Map<String, Answer> answers = new LinkedHashMap<>();
    /** 题目标识 -> 已保存的附件 */
    private Map<String, List<GsAttachmentVo>> attachments = new LinkedHashMap<>();
    /** 题目标识 -> 上传中的附件（含合并中），供断点续传 */
    private Map<String, List<GsAttachmentUploadingVo>> uploading = new LinkedHashMap<>();

    @Data
    public static class Answer {
        /** 作答值；已清空的题为 null */
        private Object value;
        private Long clientTime;
    }
}
