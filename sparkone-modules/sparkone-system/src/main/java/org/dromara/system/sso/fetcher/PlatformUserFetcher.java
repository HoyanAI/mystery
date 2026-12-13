package org.dromara.system.sso.fetcher;

import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.dromara.system.sso.dto.PlatformDept;
import org.dromara.system.sso.dto.PlatformUser;

import java.util.List;

/**
 * 平台通讯录拉取器。
 *
 * <p>每个 SSO 平台（钉钉 / 企微 / 飞书）实现一个 bean，按 {@link #platform()} 区分。</p>
 *
 * @author SparkOne
 */
public interface PlatformUserFetcher {

    /**
     * 平台代号，与 sys_tenant_sso_config.platform 保持一致
     * （dingtalk / wecom / feishu）。
     */
    String platform();

    /**
     * 拉取当前租户下该平台的部门列表（扁平结构，父 ID 用 externalId 表达）。
     *
     * @param cfg 租户的 SSO 配置
     * @return 部门列表，凭证未配置 / 网络异常时返回空列表
     */
    List<PlatformDept> fetchDepts(SysTenantSsoConfigVo cfg);

    /**
     * 拉取当前租户下该平台的用户列表。
     *
     * @param cfg 租户的 SSO 配置
     * @return 用户列表，凭证未配置 / 网络异常时返回空列表
     */
    List<PlatformUser> fetchUsers(SysTenantSsoConfigVo cfg);
}
