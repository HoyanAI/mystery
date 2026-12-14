package org.dromara.gs.round.domain.vo;

import java.io.Serializable;

/**
 * 发布结果
 *
 * @param taskCount 生成的任务数
 * @author jin
 */
public record GsRoundPublishVo(int taskCount) implements Serializable {
}
