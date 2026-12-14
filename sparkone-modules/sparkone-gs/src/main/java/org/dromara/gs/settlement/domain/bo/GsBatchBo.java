package org.dromara.gs.settlement.domain.bo;

import lombok.Data;

/**
 * 生成工资表批次
 *
 * @author jin
 */
@Data
public class GsBatchBo {

    /** 轮次；为空表示该租户全部待结算条目 */
    private Long roundId;

    /** 备注，不超过 200 字 */
    private String remark;
}
