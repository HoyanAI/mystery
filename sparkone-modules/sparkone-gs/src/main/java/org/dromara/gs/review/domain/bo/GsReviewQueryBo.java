package org.dromara.gs.review.domain.bo;

import lombok.Data;

/**
 * 审核列表查询条件
 *
 * @author jin
 */
@Data
public class GsReviewQueryBo {

    private Long roundId;
    /** scoring、rescoring 或 qc */
    private String status;
    /** 审核步骤标识 */
    private String step;
    /** 是否被 QC 抽中 */
    private Boolean qcSampled;
    private String storeCode;
    /** true 只看有 AI 判定失败题的任务 */
    private Boolean aiFailed;
    /** 仅显示当前内部退回和补正重交待重评的任务 */
    private Boolean pendingReturn;
}
