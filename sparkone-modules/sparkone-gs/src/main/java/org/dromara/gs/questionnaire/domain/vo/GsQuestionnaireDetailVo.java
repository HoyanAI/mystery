package org.dromara.gs.questionnaire.domain.vo;

import lombok.Data;
import tools.jackson.databind.JsonNode;


/**
 * 问卷详情（含草稿结构）
 *
 * @author jin
 */
@Data
public class GsQuestionnaireDetailVo {


    private Long questionnaireId;
    private Long projectId;
    private String questionnaireName;
    private String scoreMode;
    private Integer latestVersionNo;
    private String status;
    /** 草稿结构（JSON 数组） */
    private JsonNode schema;
    /** 当前草稿是否已试填通过 */
    private boolean trialPassed;
}
