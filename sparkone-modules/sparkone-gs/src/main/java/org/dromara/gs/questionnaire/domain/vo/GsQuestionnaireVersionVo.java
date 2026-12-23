package org.dromara.gs.questionnaire.domain.vo;

import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import org.dromara.gs.questionnaire.domain.GsQuestionnaireVersion;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

/**
 * 版本列表行（不含结构）
 *
 * @author jin
 */
@Data
@AutoMapper(target = GsQuestionnaireVersion.class)
public class GsQuestionnaireVersionVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long versionId;
    private Long questionnaireId;
    private Integer versionNo;
    /** 可选显示名，版本编号始终由系统生成 */
    private String versionName;
    private String scoreMode;
    /** 0 可用，1 停用 */
    private String status;
    private Date publishedTime;
}
