package org.dromara.system.sso.dto;

/**
 * 平台部门 DTO（来自 DingTalk / WeCom / Feishu）。
 *
 * @param externalId       平台方部门 ID
 * @param parentExternalId 平台方父部门 ID（根部门为空字符串或 null）
 * @param name             部门名称
 * @param order            展示顺序
 * @author SparkOne
 */
public record PlatformDept(String externalId, String parentExternalId, String name, int order) {
}
