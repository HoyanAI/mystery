package org.dromara.gs.round.domain.vo;

import java.io.Serializable;
import java.util.List;

/**
 * 名单导入结果。有任何错误行时整批不写入：successCount 为 0，failCount 为错误数，rows 列出逐行错误
 *
 * @param successCount 写入行数
 * @param failCount    错误数
 * @param rows         错误行
 * @author jin
 */
public record GsRoundImportVo(int successCount, int failCount, List<Row> rows) implements Serializable {

    /**
     * 错误行
     *
     * @param rowNum    Excel 行号
     * @param storeCode 门店编码，可能为空
     * @param message   原因
     */
    public record Row(int rowNum, String storeCode, String message) implements Serializable {
    }
}
