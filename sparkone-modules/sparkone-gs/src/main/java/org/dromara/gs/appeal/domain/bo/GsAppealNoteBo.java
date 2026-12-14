package org.dromara.gs.appeal.domain.bo;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 备注或说明：核查完成（可选备注）、驳回（原因，必填，服务里校验）
 *
 * @author jin
 */
@Data
public class GsAppealNoteBo {

    @Size(max = 500, message = "说明不能超过 500 个字符")
    private String note;
}
