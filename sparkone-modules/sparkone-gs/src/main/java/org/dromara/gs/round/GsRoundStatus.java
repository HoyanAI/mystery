package org.dromara.gs.round;

/**
 * 轮次状态
 *
 * @author jin
 */
public interface GsRoundStatus {
    /** 草稿 */
    String DRAFT = "draft";
    /** 执行中 */
    String RUNNING = "running";
    /** 收尾中 */
    String CLOSING = "closing";
    /** 已完结 */
    String FINISHED = "finished";
}
