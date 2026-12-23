package org.dromara.gs.questionnaire.domain.vo;

import lombok.Data;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.List;

/**
 * 版本详情：渲染结构与题目表
 *
 * @author jin
 */
@Data
public class GsVersionDetailVo {

    private Long versionId;
    private Long questionnaireId;
    private Integer versionNo;
    /** 可选显示名，版本编号始终由系统生成 */
    private String versionName;
    private String scoreMode;
    private String status;
    /** 发布时的渲染结构（JSON 数组） */
    private JsonNode renderSchema;
    private List<ModuleRow> modules;
    private List<QuestionRow> questions;

    /** 模块行 */
    @Data
    public static class ModuleRow {
        private String moduleKey;
        private String title;
        private Integer sort;
    }

    /** 题目行 */
    @Data
    public static class QuestionRow {
        private String questionKey;
        private String moduleKey;
        private String kind;
        private String title;
        private Integer sort;
        private BigDecimal score;
        private BigDecimal weight;
        private Boolean required;
        private String scoreSource;
        private Boolean hiddenFromVisitor;
        private Boolean hiddenFromClient;
        private Boolean transcribe;
        private JsonNode options;
        private JsonNode jumps;
        private JsonNode extra;
    }
}
