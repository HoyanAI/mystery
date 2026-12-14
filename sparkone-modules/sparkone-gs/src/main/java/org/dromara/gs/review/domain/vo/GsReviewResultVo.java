package org.dromara.gs.review.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 通过、退回、放行的结果
 *
 * @author jin
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GsReviewResultVo {

    private String status;
    private String currentStep;
}
