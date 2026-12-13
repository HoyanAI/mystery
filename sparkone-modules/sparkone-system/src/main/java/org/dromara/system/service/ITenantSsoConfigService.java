package org.dromara.system.service;

import org.dromara.system.domain.bo.SysTenantSsoConfigBo;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;

import java.util.List;

/**
 * 租户第三方登录/同步配置 Service 接口
 *
 * @author SparkOne
 */
public interface ITenantSsoConfigService {

    /**
     * 按租户查询 SSO 配置列表
     */
    List<SysTenantSsoConfigVo> listByTenant(String tenantId);

    /**
     * 按租户 + 平台定位单条配置
     */
    SysTenantSsoConfigVo getByTenantAndPlatform(String tenantId, String platform);

    /**
     * 按主键查询（带租户归属校验）
     */
    SysTenantSsoConfigVo getById(Long id);

    /**
     * 新增或修改 SSO 配置。is_dept_master 同租户互斥。
     */
    void saveOrUpdate(SysTenantSsoConfigBo bo);

    /**
     * 按主键删除
     */
    void delete(Long id);

    /**
     * 当前租户开启登录的平台列表（login_enabled=true）。
     * 供 TenantBrandService 汇聚品牌信息使用。
     */
    List<String> enabledLoginPlatforms(String tenantId);

    /**
     * 全部开启了通讯录同步（sync_enabled=true）的配置，跨租户汇总。
     * 供定时同步任务使用。
     */
    List<SysTenantSsoConfigVo> listAllSyncEnabled();

}
