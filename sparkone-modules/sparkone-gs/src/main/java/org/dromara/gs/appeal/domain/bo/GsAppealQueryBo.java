package org.dromara.gs.appeal.domain.bo;

import lombok.Data;

/**
 * 申诉列表查询
 *
 * @author jin
 */
@Data
public class GsAppealQueryBo {

    private String status;
    private Long roundId;
    /** 门店编码，模糊匹配 */
    private String storeCode;
}
