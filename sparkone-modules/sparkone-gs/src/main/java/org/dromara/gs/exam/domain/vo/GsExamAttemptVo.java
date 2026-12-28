package org.dromara.gs.exam.domain.vo;

import lombok.Data;

import java.util.Date;

/**
 * 考试记录（后台）
 *
 * @author jin
 */
@Data
public class GsExamAttemptVo {

    private Long attemptId;
    private Long visitorId;
    /** 昵称，没有昵称时为姓名 */
    private String visitorName;
    private Long roundId;
    private String roundName;
    private Integer versionNo;
    private Integer attemptNo;
    /** doing、submitted */
    private String status;
    private Integer score;
    private Integer totalScore;
    private Boolean passed;
    /** 已被重置，不再计入次数 */
    private Boolean voided;
    /** 该记录是否符合重置的业务条件 */
    private Boolean canReset;
    private Date startTime;
    private Date submitTime;
}
