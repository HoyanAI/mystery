package org.dromara.gs.dictation.domain.bo;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 重新整理：访问员改了原文后提交
 *
 * @author jin
 */
@Data
public class GsDictationOrganizeBo {
    /** 覆盖转写原文，可空（空则按现有原文重新整理）；不超过 5000 字 */
    @Size(max = 5000, message = "原文不能超过 5000 字")
    private String transcript;
}
