package org.dromara.gs.review.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 批量放行结果
 *
 * @author jin
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GsBatchReleaseVo {

    /** 放行数 */
    private Integer released;
    /** 本轮在 QC 步骤且被抽中、需逐个放行的任务数 */
    private Integer skippedSampled;
    /** 未能放行的任务数（缺判定等），规格之外的补充字段 */
    private Integer failed;
    /** 本轮仍在 QC 步骤、未被抽中的剩余任务数（因单次上限或失败未处理），可再次调用 */
    private Integer remaining;
}
