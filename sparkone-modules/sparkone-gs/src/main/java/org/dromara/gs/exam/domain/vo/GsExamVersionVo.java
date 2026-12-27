package org.dromara.gs.exam.domain.vo;

import lombok.Data;

import java.util.Date;

/**
 * 试卷版本
 *
 * @author jin
 */
@Data
public class GsExamVersionVo {

    private Long versionId;
    private Integer versionNo;
    private Integer questionCount;
    private Integer materialCount;
    private Integer passRate;
    private Integer maxAttempts;
    private Boolean shuffle;
    private Date publishedTime;
}
