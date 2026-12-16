package org.dromara.gs.settlement.domain.vo;

/** 结算人员选项，仅包含访问员编号和显示名称。 */
public record GsSettlementVisitorOptionVo(Long visitorId, String visitorName) {
}
