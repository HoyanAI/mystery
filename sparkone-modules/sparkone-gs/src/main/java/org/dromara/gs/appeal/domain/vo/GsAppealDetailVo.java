package org.dromara.gs.appeal.domain.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 申诉详情：工单全部字段、处理记录、当前身份可执行的操作，员工另带可调整题目列表（客户为 null）
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GsAppealDetailVo extends GsAppealVo {

    /** 当前身份在当前状态下可以执行的操作：accept、check、reject、adjust、withdraw、confirm、close（权限另算） */
    private List<String> actions = new ArrayList<>();
    /** 处理记录（审计日志），按时间正序 */
    private List<LogRow> logs = new ArrayList<>();
    /** 可调整的题目，仅员工返回 */
    private List<QuestionRow> adjustable;

    @Data
    public static class LogRow {
        private String action;
        private String fromStatus;
        private String toStatus;
        private String reason;
        /** 客户看到的是“平台”（自己的操作显示本人姓名） */
        private String operatorName;
        private Date operTime;
    }

    @Data
    public static class OptionRow {
        private String label;
        private String value;
        private BigDecimal score;
    }

    @Data
    public static class QuestionRow {
        private String questionKey;
        private String moduleKey;
        private String moduleTitle;
        private String title;
        private String kind;
        private String scoreSource;
        /** 满分 */
        private BigDecimal maxScore;
        private List<OptionRow> options = new ArrayList<>();
        private Integer maxRating;
        /** 当前最终答案 */
        private Object answer;
        /** 当前最终判定得分（AI、CK 计分题） */
        private BigDecimal judged;
        /** 当前得分；被跳过、不计分时为空 */
        private Double earned;
        /** 决定最终值的层：appeal、ck、ai、visitor */
        private String layer;
        private Boolean skipped;
        private Boolean needsJudge;
        /** 可以填判定得分 */
        private Boolean judgeEditable;
        /** 可以填新答案（非附件题） */
        private Boolean valueEditable;
        /** 是否已有申诉调整 */
        private Boolean appealAdjusted;
        private BigDecimal appealJudged;
        private Object appealValue;
        private String appealComment;
    }
}
