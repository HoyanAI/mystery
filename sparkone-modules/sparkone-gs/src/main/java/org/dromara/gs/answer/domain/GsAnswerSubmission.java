package org.dromara.gs.answer.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/** 正式提交的不可覆盖快照。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_answer_submission")
public class GsAnswerSubmission extends TenantEntity {
    @TableId
    private Long submissionId;
    private Long sheetId;
    private Long taskId;
    private Long visitorId;
    private Long versionId;
    private Integer submitNo;
    private Date submittedAt;
    private String answers;
    private String attachments;
}
