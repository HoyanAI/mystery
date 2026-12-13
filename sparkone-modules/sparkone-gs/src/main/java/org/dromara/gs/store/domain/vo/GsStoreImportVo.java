package org.dromara.gs.store.domain.vo;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 门店导入对象。列名与导入模板一致；编码、名称、城市必填
 *
 * @author jin
 */
@Data
@NoArgsConstructor
// 导入不允许使用 @Accessors(chain = true)，否则找不到 set 方法
public class GsStoreImportVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 门店编码 */
    @ExcelProperty(value = "门店编码")
    private String storeCode;

    /** 门店名称 */
    @ExcelProperty(value = "门店名称")
    private String storeName;

    /** 省份 */
    @ExcelProperty(value = "省份")
    private String province;

    /** 城市 */
    @ExcelProperty(value = "城市")
    private String city;

    /** 大区 */
    @ExcelProperty(value = "大区")
    private String region;

    /** 小区 */
    @ExcelProperty(value = "小区")
    private String subRegion;

    /** 地址 */
    @ExcelProperty(value = "地址")
    private String address;
}
