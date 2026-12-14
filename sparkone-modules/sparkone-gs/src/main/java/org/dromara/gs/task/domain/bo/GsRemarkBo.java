package org.dromara.gs.task.domain.bo;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 审批意见
 *
 * @author jin
 */
@Data
public class GsRemarkBo {

    /** 审批意见，可空 */
    @Size(max = 500, message = "审批意见长度不能超过{max}个字符")
    private String remark;
}
