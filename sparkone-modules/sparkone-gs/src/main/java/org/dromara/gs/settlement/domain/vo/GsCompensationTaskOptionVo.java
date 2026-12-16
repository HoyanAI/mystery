package org.dromara.gs.settlement.domain.vo;

/** 补偿任务选项，包括默认可选的承接人编号。 */
public record GsCompensationTaskOptionVo(Long taskId, String storeCode, String storeName, Long visitorId, String visitorName) {
}
