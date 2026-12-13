package org.dromara.gs.customer.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

/**
 * 客户账号的门店授权。租户级实体，同一账号同一门店唯一
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_customer_store")
public class GsCustomerStore extends TenantEntity {

    /** 主键 */
    @TableId(value = "id")
    private Long id;

    /** 客户账号的用户编号 */
    private Long userId;

    /** 门店编号 */
    private Long storeId;
}
