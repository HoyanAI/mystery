package org.dromara.gs.attachment.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 初始化附件上传
 *
 * @author jin
 */
@Data
public class GsAttachmentInitBo {

    @NotNull(message = "任务不能为空")
    private Long taskId;

    /** 当前填写页使用的版本 */
    private Long versionId;

    @NotBlank(message = "题目不能为空")
    @Size(max = 64, message = "题目标识过长")
    private String questionKey;

    @NotBlank(message = "文件名不能为空")
    @Size(max = 255, message = "文件名过长")
    private String fileName;

    @NotNull(message = "文件大小不能为空")
    private Long fileSize;

    @NotBlank(message = "文件类型不能为空")
    @Size(max = 100, message = "文件类型过长")
    private String contentType;
}
