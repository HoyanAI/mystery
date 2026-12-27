package org.dromara.gs.exam.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 考试记录。交叉数据：带租户与访问员；通识考试的租户为默认租户，轮次为空
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_exam_attempt")
public class GsExamAttempt extends TenantEntity {

    public static final String DOING = "doing";
    public static final String SUBMITTED = "submitted";

    /** 考试记录编号，同时是题目乱序的种子 */
    @TableId(value = "attempt_id")
    private Long attemptId;

    private Long paperId;

    /** 开考时的版本，判分以它为准 */
    private Long versionId;

    private Long visitorId;

    /** 轮次，通识考试为空 */
    private Long roundId;

    /** 第几次考试，从 1 起 */
    private Integer attemptNo;

    /** doing、submitted */
    private String status;

    /** 作答（jsonb，JSON 文本） */
    private String answers;

    /** 答错的题目标识（jsonb，JSON 文本） */
    private String wrongKeys;

    private Integer score;
    private Integer totalScore;
    private Boolean passed;

    /** 已被后台重置，不再计入已考次数 */
    private Boolean voided;

    private Date startTime;
    private Date submitTime;
}
