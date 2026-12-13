package org.dromara.gs.store.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

/**
 * 门店。租户级实体，编码在租户内唯一（未删除记录）
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_store")
public class GsStore extends TenantEntity {

    /** 门店编号 */
    @TableId(value = "store_id")
    private Long storeId;

    /** 门店编码 */
    private String storeCode;

    /** 门店名称 */
    private String storeName;

    /** 省份 */
    private String province;

    /** 城市 */
    private String city;

    /** 大区 */
    private String region;

    /** 小区 */
    private String subRegion;

    /** 地址 */
    private String address;

    /** 状态：0 启用，1 停用 */
    private String status;

    /** 备注 */
    private String remark;

    /** 删除标志：0 存在，1 已删除 */
    @TableLogic
    private String delFlag;
}
