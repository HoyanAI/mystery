package org.dromara.gs.appeal.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 申诉工单。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_appeal")
public class GsAppeal extends TenantEntity {

    /** 申诉编号 */
    @TableId(value = "appeal_id")
    private Long appealId;
    private Long taskId;
    private Long roundId;
    private Long storeId;
    private String storeCode;
    private String storeName;
    /** 发起时的报告版本号 */
    private Integer reportVersionNo;
    private String content;
    /** 状态，见 GsAppealStatus */
    private String status;
    private Long submitter;
    private Date submitTime;
    private String opsNote;
    private Long opsBy;
    private Date opsTime;
    private String decisionNote;
    private Long decidedBy;
    private Date decidedTime;
    /** 改分生成的报告版本号 */
    private Integer newVersionNo;
    private String closeReason;
    private Long closedBy;
    private Date closedTime;
}
