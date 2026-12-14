package org.dromara.gs.appeal.domain.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 改分预览：按调整后的最终值重新计分的结果，不保存
 *
 * @author jin
 */
@Data
public class GsAppealPreviewVo {

    /** 当前（调整前）总分 */
    private BigDecimal currentTotal;
    /** 调整后总分 */
    private BigDecimal total;
    private BigDecimal passLine;
    private Boolean currentPassed;
    private Boolean passed;
    private List<ModuleRow> modules = new ArrayList<>();
    private List<QuestionRow> questions = new ArrayList<>();

    @Data
    public static class ModuleRow {
        private String moduleKey;
        private String title;
        private BigDecimal currentScore;
        private BigDecimal score;
    }

    @Data
    public static class QuestionRow {
        private String questionKey;
        private String title;
        private BigDecimal maxScore;
        private Double currentEarned;
        private Double earned;
        private Object answer;
        private BigDecimal judged;
        private Boolean skipped;
        /** 是否被本次调整改动 */
        private Boolean changed;
    }
}
