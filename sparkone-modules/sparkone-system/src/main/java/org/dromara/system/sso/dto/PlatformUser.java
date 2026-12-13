package org.dromara.system.sso.dto;

/**
 * 平台用户 DTO（来自 DingTalk / WeCom / Feishu）。
 *
 * @param externalId       平台方用户 ID（userId / userid / open_id）
 * @param unionId          跨应用稳定 ID（unionId）
 * @param name             用户姓名
 * @param mobile           手机号（匹配本地 sys_user 的关键字段，见 D1 策略）
 * @param avatar           头像 URL（未上传至 OSS 前仅保留在 sys_social.avatar）
 * @param deptExternalId   所属部门的平台方 ID（取第一个部门）
 * @author SparkOne
 */
public record PlatformUser(String externalId, String unionId, String name, String mobile,
                           String avatar, String deptExternalId) {
}
