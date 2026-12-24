package org.dromara.gs.review.domain.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 审核详情
 *
 * @author jin
 */
@Data
public class GsReviewDetailVo {

    private GsReviewTaskVo task;
    /** 本任务内部审核退回记录，最新在前 */
    private List<GsReviewReturnVo> returnHistory = new ArrayList<>();
    /** 步骤列表，按配置顺序 */
    private List<KeyName> steps = new ArrayList<>();
    private String currentStep;
    @JsonProperty("isQcStep")
    private Boolean isQcStep;
    /** 可退回的去向，访问员显示为“访问员” */
    private List<KeyName> returnTargets = new ArrayList<>();
    private List<ModuleRow> modules = new ArrayList<>();
    private List<QuestionRow> questions = new ArrayList<>();
    private Double total;
    /** 缺判定的题标识 */
    private List<String> missing = new ArrayList<>();

    @Data
    public static class KeyName {
        private String key;
        private String name;

        public KeyName() {
        }

        public KeyName(String key, String name) {
            this.key = key;
            this.name = name;
        }
    }

    @Data
    public static class ModuleRow {
        private String moduleKey;
        private String title;
        /** 模块分，模块内缺判定时为空 */
        private Double score;
        /** 整模块被跳过 */
        private Boolean skipped;
    }

    @Data
    public static class OptionRow {
        private String label;
        private String value;
        private BigDecimal score;
    }

    @Data
    public static class VisitorLayer {
        private Object value;
    }

    @Data
    public static class AiLayer {
        /** ok、failed、pending */
        private String status;
        private BigDecimal judged;
        private String comment;
    }

    @Data
    public static class CkLayer {
        private BigDecimal judged;
        private Object value;
        private String comment;
        private String operatorName;
        private Date time;
    }

    @Data
    public static class FinalLayer {
        private Object value;
        private BigDecimal judged;
        /** 决定最终值的层：appeal、ck、ai、visitor */
        private String layer;
    }

    @Data
    public static class AttachmentRow {
        private Long attachmentId;
        private String fileName;
        private String contentType;
        private Long fileSize;
        private String previewUrl;
        /** 是否已清理（超过保存期限，文件已删除）；此时 previewUrl 为空 */
        private Boolean cleared;
    }

    @Data
    public static class DictationRow {
        private Long dictationId;
        /** transcribing、done、failed、cleared（录音已超过保存期限清理，audioUrl 为空） */
        private String status;
        /** 转写原文 */
        private String transcript;
        /** 整理后的书面答案 */
        private String organized;
        private Integer durationSec;
        private Date createTime;
        /** 录音地址：S3 为预签名地址（1 小时），本地模式为员工端内容接口 */
        private String audioUrl;
    }

    @Data
    public static class QuestionRow {
        private String questionKey;
        private String moduleKey;
        private String title;
        private String kind;
        private String scoreSource;
        private Boolean hiddenFromVisitor;
        /** 本次访问员实际可见的题目，独立于 CK 改答后的计分路径 */
        private Boolean visitorVisible;
        /** 满分 */
        private BigDecimal score;
        private List<OptionRow> options = new ArrayList<>();
        private Integer maxRating;
        private VisitorLayer visitor;
        private AiLayer ai;
        private CkLayer ck;
        @JsonProperty("final")
        private FinalLayer finalValue;
        /** 得分；被跳过、不计分、缺判定时为空 */
        private Double earned;
        private Boolean skipped;
        private Boolean needsJudge;
        private Boolean changedByVisitor;
        private List<AttachmentRow> attachments = new ArrayList<>();
        /** 口述记录（当前承接人那份答卷），按时间倒序 */
        private List<DictationRow> dictations = new ArrayList<>();
    }
}
