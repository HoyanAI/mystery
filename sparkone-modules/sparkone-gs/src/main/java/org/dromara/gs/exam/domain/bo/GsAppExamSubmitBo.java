package org.dromara.gs.exam.domain.bo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 访问员端：交卷
 *
 * @author jin
 */
@Data
public class GsAppExamSubmitBo {

    /** 题目标识对应所选选项值，没答的题可以不传 */
    @NotNull(message = "作答不能为空")
    private Map<String, List<String>> answers;
}
