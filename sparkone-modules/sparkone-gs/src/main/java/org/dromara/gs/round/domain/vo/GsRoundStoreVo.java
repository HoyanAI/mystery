package org.dromara.gs.round.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 当轮名单行
 *
 * @author jin
 */
@Data
public class GsRoundStoreVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 名单行编号 */
    private Long id;
    private Long storeId;
    private String storeCode;
    private String storeName;
    private String city;
    private String region;
    private BigDecimal basePrice;
}
