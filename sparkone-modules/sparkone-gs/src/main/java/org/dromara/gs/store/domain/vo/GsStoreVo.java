package org.dromara.gs.store.domain.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import cn.idev.excel.annotation.ExcelProperty;
import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import org.dromara.common.excel.annotation.ExcelDictFormat;
import org.dromara.common.excel.convert.ExcelDictConvert;
import org.dromara.gs.store.domain.GsStore;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

/**
 * 门店返回对象
 *
 * @author jin
 */
@Data
@ExcelIgnoreUnannotated
@AutoMapper(target = GsStore.class)
public class GsStoreVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 门店编号 */
    private Long storeId;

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

    /** 状态：0 启用，1 停用 */
    @ExcelProperty(value = "状态", converter = ExcelDictConvert.class)
    @ExcelDictFormat(readConverterExp = "0=启用,1=停用")
    private String status;

    /** 备注 */
    @ExcelProperty(value = "备注")
    private String remark;

    /** 创建时间 */
    @ExcelProperty(value = "创建时间")
    private Date createTime;
}
