package org.dromara.system.domain.bo;

import io.github.linpeilie.annotations.AutoMapper;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.core.validate.AddGroup;
import org.dromara.common.core.validate.EditGroup;
import org.dromara.common.mybatis.core.domain.BaseEntity;
import org.dromara.system.domain.SysTenantSsoConfig;

/**
 * 租户第三方登录/同步配置业务对象 sys_tenant_sso_config
 *
 * @author SparkOne
 */
@Data
@EqualsAndHashCode(callSuper = true)
@AutoMapper(target = SysTenantSsoConfig.class, reverseConvertGenerate = false)
public class SysTenantSsoConfigBo extends BaseEntity {

    /**
     * 主键
     */
    @NotNull(message = "id不能为空", groups = { EditGroup.class })
    private Long id;

    /**
     * 租户编号
     */
    private String tenantId;

    /**
     * 平台 dingtalk / wecom / feishu
     */
    @NotBlank(message = "平台不能为空", groups = { AddGroup.class, EditGroup.class })
    @Pattern(regexp = "^(dingtalk|wecom|feishu)$", message = "平台仅支持 dingtalk / wecom / feishu")
    private String platform;

    /**
     * 应用 AppKey / ClientId
     */
    private String appId;

    /**
     * 应用 AppSecret（AES 加密存储）
     */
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
