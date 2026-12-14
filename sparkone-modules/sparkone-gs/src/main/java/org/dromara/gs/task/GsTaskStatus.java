package org.dromara.gs.task;

/**
 * 单店任务状态
 *
 * @author jin
 */
public interface GsTaskStatus {
    /** 待分配 */
    String UNASSIGNED = "unassigned";
    /** 待准入 */
    String GATED = "gated";
    /** 待执行 */
    String READY = "ready";
    /** 执行中 */
    String DOING = "doing";
    /** 评分中 */
    String SCORING = "scoring";
    /** 待 QC */
    String QC = "qc";
    /** 待补正 */
    String RETURNED = "returned";
    /** 已放行 */
    String RELEASED = "released";
    /** 已取消 */
    String CANCELLED = "cancelled";
}
