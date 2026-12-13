package org.dromara.system.domain.vo;

import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import org.dromara.common.sensitive.annotation.Sensitive;
import org.dromara.common.sensitive.core.SensitiveStrategy;
import org.dromara.system.domain.SysTenantSsoConfig;

import java.io.Serial;
import java.io.Serializable;

/**
 * 租户第三方登录/同步配置视图对象 sys_tenant_sso_config
 *
 * @author SparkOne
 */
@Data
@AutoMapper(target = SysTenantSsoConfig.class)
public class SysTenantSsoConfigVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    private Long id;

    /**
     * 租户编号
     */
    private String tenantId;

    /**
     * 平台 dingtalk / wecom / feishu
     */
    private String platform;

    /**
     * 应用 AppKey / ClientId
     */
    private String appId;

    /**
     * 应用 AppSecret（AES 加密存储，脱敏返回）
     */
    @Sensitive(strategy = SensitiveStrategy.PASSWORD)
    private String appSecret;

    /**
     * 企业 ID
     */
    private String corpId;

    /**
     * 自建应用 AgentId
     */
    private String agentId;

    /**
     * OAuth 回调地址
     */
    private String redirectUri;

    /**
     * 是否开启通讯录同步
     */
    private Boolean syncEnabled;

    /**
     * 是否允许此平台登录
     */
    private Boolean loginEnabled;

    /**
     * 是否为部门架构权威源（每租户只允许一个为 1）
     */
    private Boolean isDeptMaster;

    /**
     * 其他扩展配置（JSON 字符串）
     */
    private String extraConfig;

}
