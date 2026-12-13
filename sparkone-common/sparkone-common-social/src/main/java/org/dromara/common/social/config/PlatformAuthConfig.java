package org.dromara.common.social.config;

import lombok.Builder;
import lombok.Data;

/**
 * 租户级第三方登录配置（从 sys_tenant_sso_config 转换而来）。
 *
 * <p>定义在 common-social 模块内，避免 common → system 的反向依赖；
 * 调用方（sparkone-admin）在持有 {@code SysTenantSsoConfigVo} 时自行转换。</p>
 *
 * @author SparkOne
 */
@Data
@Builder
public class PlatformAuthConfig {

    /**
     * 平台 dingtalk / wecom / feishu
     */
    private String platform;

    /**
     * 应用 AppKey / ClientId
     */
    private String appId;

    /**
     * 应用 AppSecret（已由 @EncryptField 自动解密）
     */
    private String appSecret;

    /**
     * 企业 ID（钉钉/企微）
     */
    private String corpId;

    /**
     * 自建应用 AgentId（企微）
     */
    private String agentId;

    /**
     * OAuth 回调地址
     */
    private String redirectUri;

}
