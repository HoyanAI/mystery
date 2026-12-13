package org.dromara.system.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.encrypt.annotation.EncryptField;
import org.dromara.common.tenant.core.TenantEntity;

import java.io.Serial;

/**
 * 租户第三方登录/同步配置对象 sys_tenant_sso_config
 *
 * @author SparkOne
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_tenant_sso_config")
public class SysTenantSsoConfig extends TenantEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键（DB BIGSERIAL 自增）
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 平台 dingtalk / wecom / feishu
     */
    private String platform;

    /**
     * 应用 AppKey / ClientId
     */
    private String appId;

    /**
     * 应用 AppSecret（AES 加密存储）
     */
    @EncryptField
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
