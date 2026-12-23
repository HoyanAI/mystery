package org.dromara.gs.questionnaire.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 发布结果
 *
 * @author jin
 */
@Data
@AllArgsConstructor
public class GsPublishResultVo {

    private Long versionId;
    private Integer versionNo;
    private String versionName;
    private java.util.List<GsPublishImpactVo.RoundImpact> rounds;
}
