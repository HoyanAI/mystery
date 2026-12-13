package org.dromara.gs.questionnaire.domain.bo;

import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * 试填入参：题目标识 -> 作答值（选项值、选项值数组、数值、文本或 {"judged": 数值}）
 *
 * @author jin
 */
@Data
public class GsQuestionnaireTrialBo {

    /** 作答 */
    private Map<String, Object> answers = new HashMap<>();
}
