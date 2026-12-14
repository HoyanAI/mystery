package org.dromara.gs.answer.domain.vo;

import lombok.Data;
import org.dromara.gs.questionnaire.engine.SubmitChecker;

import java.util.List;

/**
 * 提交结果。有缺项时 missing 非空，且没有提交
 *
 * @author jin
 */
@Data
public class GsAppSubmitVo {
    private String status;
    private Integer submitCount;
    private List<SubmitChecker.Missing> missing;
}
