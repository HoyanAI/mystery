package org.dromara.gs.answer;

/**
 * 答卷状态
 *
 * @author jin
 */
public interface GsSheetStatus {
    /** 草稿（填写中） */
    String DRAFT = "draft";
    /** 已提交 */
    String SUBMITTED = "submitted";
    /** 已退回待补正 */
    String RETURNED = "returned";
}
