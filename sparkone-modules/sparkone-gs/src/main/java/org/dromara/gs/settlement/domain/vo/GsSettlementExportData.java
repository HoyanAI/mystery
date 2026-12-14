package org.dromara.gs.settlement.domain.vo;

import java.util.List;

/**
 * 批次导出的两个工作表数据
 *
 * @param batchNo 批次号
 * @param summary 按访问员汇总
 * @param details 明细
 * @author jin
 */
public record GsSettlementExportData(String batchNo, List<GsSettlementSummaryExportVo> summary,
                                     List<GsSettlementDetailExportVo> details) {
}
