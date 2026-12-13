package org.dromara.web.domain.vo;

import lombok.Data;

import java.util.List;

/**
 * 租户品牌 / 登录方式 视图对象
 *
 * @author SparkOne
 */
@Data
public class TenantBrandVo {

    /**
     * 租户 ID
     */
    private String tenantId;

    /**
     * 租户短代码（子域名前缀）
     */
    private String tenantCode;

    /**
     * 品牌名称
     */
    private String brandName;

    /**
     * 租户 Logo URL
     */
    private String logoUrl;

    /**
     * 登录方式 PASSWORD_ONLY / SSO_ONLY / BOTH
     */
    private String loginMode;

    /**
     * 已启用的 SSO 登录平台列表
     */
    private List<String> ssoPlatforms;
}
