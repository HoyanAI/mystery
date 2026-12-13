package org.dromara.gs.questionnaire.domain.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 试填结果
 *
 * @author jin
 */
@Data
public class GsTrialResultVo {

    /** 被跳过的题 */
    private List<String> skipped;
    /** 整页略过的模块 */
    private List<String> skippedModules;
    /** 每题得分，不计分或被跳过为 null */
    private Map<String, Double> questionScores;
    /** 模块分 */
    private Map<String, Double> moduleScores;
    /** 总分 */
    private Double total;
    /** 必答未答 */
    private List<String> missingRequired;
    /** 没有必答未答即通过，通过才记录试填哈希 */
    private boolean passed;
}
