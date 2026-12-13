package org.dromara.web.service;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.constant.CacheNames;
import org.dromara.common.core.domain.event.TenantBrandUpdatedEvent;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.common.tenant.resolver.TenantResolver;
import org.dromara.system.domain.SysTenant;
import org.dromara.system.mapper.SysTenantMapper;
import org.dromara.system.service.ITenantSsoConfigService;
import org.dromara.web.domain.vo.TenantBrandVo;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 租户品牌 / 登录方式查询服务
 * <p>
 * 实现 {@link TenantResolver} 供 {@code TenantResolveFilter} 解析 tenantCode -> tenantId，
 * 并通过 Spring Cache 将结果缓存 30 天。
 *
 * @author SparkOne
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TenantBrandService implements TenantResolver {

    private final SysTenantMapper sysTenantMapper;
    private final ITenantSsoConfigService tenantSsoConfigService;

    /**
     * 根据 tenantCode 查询租户品牌信息。
     * 结果缓存在 {@link CacheNames#TENANT_BRAND} 中。
     */
    @Cacheable(cacheNames = CacheNames.TENANT_BRAND, key = "#code")
    public TenantBrandVo getByCode(String code) {
        SysTenant tenant = TenantHelper.ignore(() -> sysTenantMapper.selectOne(
            Wrappers.lambdaQuery(SysTenant.class).eq(SysTenant::getTenantCode, code)));
        return buildBrandVo(tenant);
    }

    /**
     * 根据 tenantId 查询租户品牌信息。
     */
    public TenantBrandVo getByTenantId(String tenantId) {
        if (ObjectUtil.isEmpty(tenantId)) {
            return null;
        }
        SysTenant tenant = TenantHelper.ignore(() -> sysTenantMapper.selectOne(
            Wrappers.lambdaQuery(SysTenant.class).eq(SysTenant::getTenantId, tenantId)));
        return buildBrandVo(tenant);
    }

    /**
     * 解析 tenantCode -> tenantId，共享 {@link #getByCode} 的缓存。
     */
    @Override
    public String resolveTenantIdByCode(String code) {
        // 通过 Spring AOP 代理调用以触发 @Cacheable；此处走的是外部调用方
        TenantBrandVo vo = getByCode(code);
        return vo == null ? null : vo.getTenantId();
    }

    /**
     * 监听租户品牌变更事件，及时清理缓存。
     * 注解要放在监听方法上：同类内部调用不走代理，缓存注解不会生效。
     */
    @EventListener
    @CacheEvict(cacheNames = CacheNames.TENANT_BRAND, key = "#evt.tenantCode()", condition = "#evt.tenantCode() != null")
    public void onTenantBrandUpdated(TenantBrandUpdatedEvent evt) {
        // intentionally empty; handled by Spring Cache
    }

    private TenantBrandVo buildBrandVo(SysTenant tenant) {
        if (ObjectUtil.isNull(tenant)) {
            return null;
        }

        String tenantId = tenant.getTenantId();
        List<String> platforms = tenantSsoConfigService.enabledLoginPlatforms(tenantId);

        TenantBrandVo vo = new TenantBrandVo();
        vo.setTenantId(tenantId);
        vo.setTenantCode(tenant.getTenantCode());
        vo.setBrandName(tenant.getBrandName());
        vo.setLogoUrl(tenant.getLogoUrl());
        vo.setLoginMode(tenant.getLoginMode());
        vo.setSsoPlatforms(platforms);
        return vo;
    }
}
