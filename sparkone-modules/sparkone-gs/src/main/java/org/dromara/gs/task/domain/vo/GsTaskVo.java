package org.dromara.gs.task.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 单店任务返回对象
 *
 * @author jin
 */
@Data
public class GsTaskVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long taskId;
    private Long roundId;
    private String roundName;
    private Long storeId;
    private String storeCode;
    private String storeName;
    private String province;
    private String city;
    private String region;
    private String subRegion;
    private String address;
    private BigDecimal basePrice;
    private BigDecimal finalPrice;
    private Long visitorId;
    /** 访问员昵称，没有昵称时为打码手机号 */
    private String visitorName;
    /** unassigned、gated、ready、doing、scoring、rescoring、qc、returned、released、cancelled */
    private String status;
    /** 项目详情展示阶段，待分配时区分未邀、待回复和待选人。 */
    private String dispatchStage;
    private Integer pendingInviteCount;
    private Integer acceptedInviteCount;
    private String gateReason;
    private Boolean canAdmit;
    private String currentStep;
    private Date readyTime;
    private String cancelReason;
    private Date createTime;
}
