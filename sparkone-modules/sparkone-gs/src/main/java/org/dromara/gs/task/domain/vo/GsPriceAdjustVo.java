package org.dromara.gs.task.domain.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import org.dromara.common.translation.annotation.Translation;
import org.dromara.common.translation.constant.TransConstant;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 调价记录返回对象
 *
 * @author jin
 */
@Data
public class GsPriceAdjustVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long adjustId;
    private BigDecimal oldPrice;
    private BigDecimal newPrice;
    /** 相对基准价上调百分比，基准价为 0 时为空 */
    private BigDecimal ratio;
    private String reason;
    /** approved、pending、rejected */
    private String status;
    /** 申请人编号，供翻译用 */
    @JsonIgnore
    private Long applicant;
    @Translation(type = TransConstant.USER_ID_TO_NAME, mapper = "applicant")
    private String applicantName;
    /** 审批人编号，供翻译用 */
    @JsonIgnore
    private Long approver;
    @Translation(type = TransConstant.USER_ID_TO_NAME, mapper = "approver")
    private String approverName;
    private Date approveTime;
    private String approveRemark;
    private Date createTime;
}
