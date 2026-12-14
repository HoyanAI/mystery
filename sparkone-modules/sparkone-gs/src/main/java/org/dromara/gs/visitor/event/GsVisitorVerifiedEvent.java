package org.dromara.gs.visitor.event;

/**
 * 访问员认证审核通过。任务模块监听后，把该访问员满足开放规则的待准入任务推进为待执行
 *
 * @param visitorId 访问员编号
 * @author jin
 */
public record GsVisitorVerifiedEvent(Long visitorId) {
}
