package org.dromara.gs.invitation.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 准入记录。交叉数据：某一轮某位访问员是否通过
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_admission")
public class GsAdmission extends TenantEntity {

    /** 准入编号 */
    @TableId(value = "admission_id")
    private Long admissionId;
    private Long roundId;
    private Long visitorId;
    private Boolean passed;
    private Date passedTime;
    /** 来源：manual 手工标记，exam 考试通过或免考 */
    private String source;
    private Long operator;
}
