package org.dromara.gs.review.domain.vo;

import java.util.Date;

/** 审核步骤之间的退回。与退给访问员的补正意见分开。 */
public record GsReviewReturnVo(String fromStepName, String toStepName, String reason, Date returnedAt, String operatorName,
                               boolean visitorCorrection) {
}
