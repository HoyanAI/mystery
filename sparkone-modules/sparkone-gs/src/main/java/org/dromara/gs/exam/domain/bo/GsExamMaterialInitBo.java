package org.dromara.gs.exam.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 初始化培训材料上传
 *
 * @author jin
 */
@Data
public class GsExamMaterialInitBo {

    /** 标题 */
    @NotBlank(message = "材料标题不能为空")
    @Size(max = 100, message = "材料标题不能超过{max}个字")
    private String title;

    /** 文件名 */
    @NotBlank(message = "文件名不能为空")
    @Size(max = 255, message = "文件名不能超过{max}个字")
    private String fileName;

    /** 内容类型 */
    @NotBlank(message = "文件类型不能为空")
    private String contentType;

    /** 文件大小（字节） */
    @NotNull(message = "文件大小不能为空")
    private Long fileSize;
}
