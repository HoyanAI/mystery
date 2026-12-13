package org.dromara.gs.visitor.event;

/**
 * 访问员被停用或拉黑。后续由任务相关模块监听，撤回其在所有租户未完成的任务
 *
 * @param visitorId 访问员编号
 * @param reason    原因
 * @author jin
 */
public record GsVisitorDeactivatedEvent(Long visitorId, String reason) {
}
