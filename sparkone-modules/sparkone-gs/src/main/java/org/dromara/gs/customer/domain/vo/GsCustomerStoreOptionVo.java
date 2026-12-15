package org.dromara.gs.customer.domain.vo;

import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import org.dromara.gs.store.domain.GsStore;

import java.io.Serial;
import java.io.Serializable;

/** 客户授权弹窗仅展示识别门店所需的字段。 */
@Data
@AutoMapper(target = GsStore.class)
public class GsCustomerStoreOptionVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long storeId;
    private String storeCode;
    private String storeName;
    private String city;
    private String region;
    private String subRegion;
}
