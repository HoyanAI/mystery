package org.dromara.gs.round.importer;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 名单导入行：门店编码、基准价。基准价按文本读入，由监听器校验格式
 *
 * @author jin
 */
@Data
@NoArgsConstructor
// 导入不允许使用 @Accessors(chain = true)，否则找不到 set 方法
public class GsRoundStoreImportVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 门店编码 */
    @ExcelProperty(value = "门店编码")
    private String storeCode;

    /** 基准价 */
    @ExcelProperty(value = "基准价")
    private String basePrice;
}
