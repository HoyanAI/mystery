package org.dromara.gs.invitation.domain.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Date;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 访问员端邀请
 *
 * @author jin
 */
@Data
public class GsInvitationAppVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 邀请编号 */
    private Long invitationId;

    /** 任务编号 */
    private Long taskId;

    /** 轮次编号 */
    private Long roundId;

    /** 访问员编号 */
    private Long visitorId;

    /** 访问员昵称 */
    private String visitorName;

    /** 状态 */
    private String status;

    /** 发送时间 */
    private Date sentTime;

    /** 过期时间 */
    private Date expireTime;

    /** 响应时间 */
    private Date respondTime;

    /** 品牌名称 */
    private String tenantName;

    /** 门店名称 */
    private String storeName;

    /** 门店地址 */
    private String storeAddress;

    /** 城市 */
    private String city;

    /** 单价 */
    private BigDecimal finalPrice;

    /** 轮次名称 */
    private String roundName;

    /** 轮次开始日期 */
    private LocalDate startDate;

    /** 轮次结束日期 */
    private LocalDate endDate;
}
