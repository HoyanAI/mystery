package org.dromara.gs.invitation.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 邀请。交叉数据：带租户编号与访问员编号
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_invitation")
public class GsInvitation extends TenantEntity {

    /** 邀请编号 */
    @TableId(value = "invitation_id")
    private Long invitationId;
    private Long taskId;
    private Long roundId;
    private Long visitorId;
    /** 状态，见 GsInvitationStatus */
    private String status;
    private Long sentBy;
    private Date sentTime;
    private Date expireTime;
    private Date respondTime;
    private String remark;
}
