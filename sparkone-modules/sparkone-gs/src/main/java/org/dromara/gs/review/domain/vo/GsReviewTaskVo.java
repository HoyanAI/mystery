package org.dromara.gs.review.domain.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 审核列表行，也是详情里的 task
 *
 * @author jin
 */
@Data
public class GsReviewTaskVo {

    private Long taskId;
    private Long roundId;
    private String roundName;
    private String storeCode;
    private String storeName;
    private String city;
    private Long visitorId;
    private String visitorName;
    /** scoring、rescoring、qc */
    private String status;
    private String currentStep;
    private String currentStepName;
    /** 当前承接人对本任务成功正式交卷的次数 */
    private Integer submitCount;
    private GsReviewReturnVo pendingReturn;
    /** 当前账号只能查看，不能接手此答卷的审核。 */
    private boolean ckReadOnly;
    /** 待判定题数（没有判定得分的 AI、CK 计分题） */
    private Integer pendingCount;
    /** AI 判定失败的题数 */
    private Integer aiFailedCount;
    /** 当前总分（按最终值即时计算，缺判定时为空） */
    private Double total;
    private Boolean qcSampled;
    private Date lastSubmitTime;
    /** 以下仅详情带 */
    private BigDecimal finalPrice;
    private String returnReason;
}
