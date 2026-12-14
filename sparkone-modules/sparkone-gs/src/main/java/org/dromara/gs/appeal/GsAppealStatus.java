package org.dromara.gs.appeal;

import java.util.Set;

/**
 * 申诉工单状态
 *
 * @author jin
 */
public interface GsAppealStatus {
    /** 已提交 */
    String SUBMITTED = "submitted";
    /** 营运核查中 */
    String OPS_CHECKING = "ops_checking";
    /** 待 AM 裁定 */
    String PENDING_AM = "pending_am";
    /** 已驳回 */
    String REJECTED = "rejected";
    /** 已改分 */
    String ADJUSTED = "adjusted";
    /** 已关闭 */
    String CLOSED = "closed";

    /** 未关闭的状态（同一份报告同时只允许一个） */
    Set<String> OPEN = Set.of(SUBMITTED, OPS_CHECKING, PENDING_AM, REJECTED, ADJUSTED);
}
