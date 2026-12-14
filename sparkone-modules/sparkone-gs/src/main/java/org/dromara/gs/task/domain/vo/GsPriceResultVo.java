package org.dromara.gs.task.domain.vo;

import java.io.Serializable;

/**
 * 调价结果
 *
 * @param applied  是否已直接生效（false 表示进入待审批）
 * @param adjustId 调价记录编号
 * @author jin
 */
public record GsPriceResultVo(boolean applied, Long adjustId) implements Serializable {
}
