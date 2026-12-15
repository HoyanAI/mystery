package org.dromara.gs.store.domain.bo;

import io.github.linpeilie.annotations.AutoMapper;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.core.validate.AddGroup;
import org.dromara.common.core.validate.EditGroup;
import org.dromara.common.mybatis.core.domain.BaseEntity;
import org.dromara.gs.store.domain.GsStore;

/**
 * 门店入参与查询条件
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@AutoMapper(target = GsStore.class, reverseConvertGenerate = false)
public class GsStoreBo extends BaseEntity {

    /** 门店编号 */
    private Long storeId;

    /** 门店编码 */
    @NotBlank(message = "门店编码不能为空")
    @Size(max = 64, message = "门店编码长度不能超过{max}个字符")
    private String storeCode;

    /** 门店名称 */
    @NotBlank(message = "门店名称不能为空")
    @Size(max = 100, message = "门店名称长度不能超过{max}个字符")
    private String storeName;

    /** 省份 */
    @Size(max = 50, message = "省份长度不能超过{max}个字符")
    private String province;

    /** 城市 */
    @NotBlank(message = "城市不能为空")
    @Size(max = 50, message = "城市长度不能超过{max}个字符")
    private String city;

    /** 大区 */
    @Size(max = 50, message = "大区长度不能超过{max}个字符")
    private String region;

    /** 小区 */
    @Size(max = 50, message = "小区长度不能超过{max}个字符")
    private String subRegion;

    /** 地址 */
    @Size(max = 255, message = "地址长度不能超过{max}个字符")
    private String address;

    /** 状态：0 启用，1 停用。修改时空白表示保留原状态 */
    @Pattern(regexp = "[01]", groups = AddGroup.class, message = "状态取值不正确")
    @Pattern(regexp = "[01]|\\s*", groups = EditGroup.class, message = "状态取值不正确")
    private String status;

    /** 备注 */
    @Size(max = 500, message = "备注长度不能超过{max}个字符")
    private String remark;
}
