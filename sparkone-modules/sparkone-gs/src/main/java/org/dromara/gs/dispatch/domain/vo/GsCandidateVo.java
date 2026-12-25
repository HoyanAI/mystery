package org.dromara.gs.dispatch.domain.vo;

import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 派店候选人
 *
 * @author jin
 */
@Data
public class GsCandidateVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 访问员编号 */
    private Long visitorId;

    /** 昵称 */
    private String nickName;

    /** 手机号，仅派店选人时向可发送邀请的账号展示完整号码 */
    private String mobile;

    /** 常驻城市 */
    private String city;

    /** 认证状态 */
    private String authStatus;

    /** 已完成任务数 */
    private Integer completedCount;

    /** 最近执行日期 */
    private Date lastExecutedDate;

    /** 本租户历史平均单价，没有承接记录为空 */
    private BigDecimal avgPrice;

    /** 本租户最近一次承接时间 */
    private Date lastAssignedTime;

    /** 是否去过这家门店 */
    private Boolean visitedThisStore;

    /** 是否触犯重复限制，触犯者不能邀请 */
    private Boolean repeatBlocked;

    /** 触犯原因 */
    private String repeatReason;
}
