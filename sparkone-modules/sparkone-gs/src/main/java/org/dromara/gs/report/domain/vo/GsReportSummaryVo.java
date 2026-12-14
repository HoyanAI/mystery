package org.dromara.gs.report.domain.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 全国汇总
 *
 * @author jin
 */
@Data
public class GsReportSummaryVo {

    /** 合格线（取轮次快照，缺省 80） */
    private BigDecimal passLine;
    private List<Row> rows = new ArrayList<>();
    /** 各模块平均分；仅全国维度返回，其他维度为空数组 */
    private List<ModuleAverage> moduleAverages = new ArrayList<>();

    @Data
    public static class Row {
        /** 分组键：全国为 all，大区为大区名，小区为“大区/小区”，门店为门店编号 */
        private String key;
        private String label;
        /** 大区（小区、门店维度才有） */
        private String region;
        /** 门店编码（门店维度才有） */
        private String storeCode;
        /** 未取消的任务数 */
        private Long taskCount;
        private Long releasedCount;
        /** 完成率（百分数 0 到 100，2 位小数），任务数为 0 时为 null */
        private BigDecimal completionRate;
        /** 已放行任务最新报告总分平均（2 位小数），没有放行时为 null */
        private BigDecimal avgTotal;
        private Long passCount;
        /** 通过率（百分数 0 到 100，2 位小数），没有放行时为 null */
        private BigDecimal passRate;
    }

    @Data
    public static class ModuleAverage {
        private String moduleKey;
        private String title;
        private BigDecimal avg;
    }
}
