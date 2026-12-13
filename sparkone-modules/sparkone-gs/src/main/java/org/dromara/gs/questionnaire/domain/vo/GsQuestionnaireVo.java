package org.dromara.gs.questionnaire.domain.vo;

import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import org.dromara.gs.questionnaire.domain.GsQuestionnaire;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

/**
 * 问卷列表行（不含结构）
 *
 * @author jin
 */
@Data
@AutoMapper(target = GsQuestionnaire.class)
public class GsQuestionnaireVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 问卷编号 */
    private Long questionnaireId;

    /** 所属项目 */
    private Long projectId;

    /** 问卷名称 */
    private String questionnaireName;

    /** 计分模式 */
    private String scoreMode;

    /** 最近发布的版本号 */
    private Integer latestVersionNo;

    /** 状态：0 启用，1 停用 */
    private String status;

    /** 创建时间 */
    private Date createTime;
}
