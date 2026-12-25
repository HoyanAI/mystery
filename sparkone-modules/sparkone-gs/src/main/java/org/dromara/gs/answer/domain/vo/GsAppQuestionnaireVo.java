package org.dromara.gs.answer.domain.vo;

import lombok.Data;
import tools.jackson.databind.JsonNode;

import java.util.List;

/**
 * 访问员端：下发的问卷。不含对访问员隐藏的题，也不含分值、权重、评分来源、选项分值、hiddenFromClient
 *
 * @author jin
 */
@Data
public class GsAppQuestionnaireVo {

    private Long versionId;
    /** 本次答题或补正路径上已确认和待确认的题目总数 */
    private int totalCount;
    private int completedCount;
    /** 题目已确认完毕，等待正式交卷 */
    private boolean finished;
    /** 保留旧客户端字段，交卷后不再下发问卷 */
    private Boolean readonly;
    /** 过滤后的渲染结构（form-create 规则） */
    private JsonNode renderSchema;
    private List<ModuleRow> modules;
    private List<QuestionRow> questions;

    @Data
    public static class ModuleRow {
        private String moduleKey;
        private String title;
        private List<String> questionKeys;
    }

    @Data
    public static class QuestionRow {
        private String questionKey;
        private String moduleKey;
        private String title;
        private String kind;
        private Boolean required;
        /** 选项值 -> 目标题标识（或 $end），已按隐藏题改写 */
        private java.util.Map<String, String> jumps;
        private List<OptionRow> options;
        /** 仅评分题有值 */
        private Integer maxRating;
        /** 是否开启口述转写（B11，仅文本题有意义） */
        private Boolean transcribe;
        /** 仅附件题有值 */
        private AttachmentRule attachment;
    }

    @Data
    public static class OptionRow {
        private String label;
        private String value;
    }

    @Data
    public static class AttachmentRule {
        /** image、audio、video、document */
        private String kind;
        /** 允许的扩展名；为空表示题目格式设置有误，不允许上传 */
        private List<String> accept;
        private Integer maxCount;
    }
}
