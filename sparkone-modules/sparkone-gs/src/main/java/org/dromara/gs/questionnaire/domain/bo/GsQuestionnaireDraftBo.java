package org.dromara.gs.questionnaire.domain.bo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import tools.jackson.databind.JsonNode;

/**
 * 保存草稿入参
 *
 * @author jin
 */
@Data
public class GsQuestionnaireDraftBo {

    /** 规则数组 */
    @NotNull(message = "问卷结构不能为空")
    private JsonNode schema;
}
