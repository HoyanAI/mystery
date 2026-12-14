package org.dromara.gs.attachment.domain.bo;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 取分片上传地址
 *
 * @author jin
 */
@Data
public class GsAttachmentPartUrlsBo {

    /** 分片号，一次最多 100 个 */
    @NotEmpty(message = "分片号不能为空")
    @Size(max = 100, message = "一次最多取{max}个分片地址")
    private List<Integer> partNumbers;
}
