package org.dromara.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.domain.event.TenantBrandUpdatedEvent;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.system.domain.SysTenantSsoConfig;
import org.dromara.system.domain.bo.SysTenantSsoConfigBo;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.dromara.system.domain.vo.SysTenantVo;
import org.dromara.system.mapper.SysTenantSsoConfigMapper;
import org.dromara.system.service.ITenantSsoConfigService;
import org.dromara.system.service.ISysTenantService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 租户第三方登录/同步配置 Service 实现
 *
 * @author SparkOne
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TenantSsoConfigServiceImpl implements ITenantSsoConfigService {

    private final SysTenantSsoConfigMapper baseMapper;
    private final ISysTenantService tenantService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public List<SysTenantSsoConfigVo> listByTenant(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            return Collections.emptyList();
        }
        return TenantHelper.dynamic(tenantId, () -> baseMapper.selectVoList(
            Wrappers.<SysTenantSsoConfig>lambdaQuery().eq(SysTenantSsoConfig::getTenantId, tenantId)));
    }

    @Override
    public SysTenantSsoConfigVo getByTenantAndPlatform(String tenantId, String platform) {
        if (StringUtils.isBlank(tenantId) || StringUtils.isBlank(platform)) {
            return null;
        }
        return TenantHelper.dynamic(tenantId, () -> baseMapper.selectVoOne(
            Wrappers.<SysTenantSsoConfig>lambdaQuery()
                .eq(SysTenantSsoConfig::getTenantId, tenantId)
                .eq(SysTenantSsoConfig::getPlatform, platform)));
    }

    @Override
    public SysTenantSsoConfigVo getById(Long id) {
        if (id == null) {
            return null;
        }
        SysTenantSsoConfigVo vo = TenantHelper.ignore(() -> baseMapper.selectVoById(id));
        if (vo == null) {
            return null;
        }
        String currentTenant = TenantHelper.getTenantId();
        if (StringUtils.isNotBlank(currentTenant) && !Objects.equals(currentTenant, vo.getTenantId())) {
            throw new ServiceException("无权访问该租户 SSO 配置");
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveOrUpdate(SysTenantSsoConfigBo bo) {
        String tenantId = resolveTenantId(bo);
        if (StringUtils.isBlank(tenantId)) {
            throw new ServiceException("租户未识别，无法保存 SSO 配置");
        }

        SysTenantSsoConfig entity = BeanUtil.toBean(bo, SysTenantSsoConfig.class);
        if (entity == null) {
            throw new ServiceException("无效的 SSO 配置参数");
        }
        entity.setTenantId(tenantId);
        // PG JSONB 列不接受空字符串，空白值统一置 null
        if (StringUtils.isBlank(entity.getExtraConfig())) {
            entity.setExtraConfig(null);
        }

        // is_dept_master 互斥：若设为 true，则重置该租户其他行为 false
        if (Boolean.TRUE.equals(bo.getIsDeptMaster())) {
            TenantHelper.ignore(() -> baseMapper.update(null, Wrappers.<SysTenantSsoConfig>lambdaUpdate()
                .eq(SysTenantSsoConfig::getTenantId, tenantId)
                .ne(bo.getId() != null, SysTenantSsoConfig::getId, bo.getId())
                .set(SysTenantSsoConfig::getIsDeptMaster, false)));
        }

        TenantHelper.dynamic(tenantId, () -> {
            if (bo.getId() == null) {
                baseMapper.insert(entity);
            } else {
                baseMapper.updateById(entity);
            }
        });

        publishBrandUpdated(tenantId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (id == null) {
            return;
        }
        SysTenantSsoConfig existing = TenantHelper.ignore(() -> baseMapper.selectById(id));
        if (existing == null) {
            return;
        }
        String tenantId = existing.getTenantId();
        String currentTenant = TenantHelper.getTenantId();
        if (StringUtils.isNotBlank(currentTenant) && !Objects.equals(currentTenant, tenantId)) {
            throw new ServiceException("无权删除该租户 SSO 配置");
        }
        TenantHelper.ignore(() -> baseMapper.deleteById(id));
        publishBrandUpdated(tenantId);
    }

    @Override
    public List<String> enabledLoginPlatforms(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            return Collections.emptyList();
        }
        List<SysTenantSsoConfig> list = TenantHelper.dynamic(tenantId, () -> baseMapper.selectList(
            Wrappers.<SysTenantSsoConfig>lambdaQuery()
                .eq(SysTenantSsoConfig::getTenantId, tenantId)
                .eq(SysTenantSsoConfig::getLoginEnabled, true)));
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        return list.stream().map(SysTenantSsoConfig::getPlatform).toList();
    }

    @Override
    public List<SysTenantSsoConfigVo> listAllSyncEnabled() {
        return TenantHelper.ignore(() -> baseMapper.selectVoList(
            Wrappers.<SysTenantSsoConfig>lambdaQuery().eq(SysTenantSsoConfig::getSyncEnabled, true)));
    }

    /**
     * 从 BO 或当前上下文解析租户 ID。
     *
     * <p>跨租户操作（BO.tenantId ≠ 登录租户）必须是超管，否则抛 {@link ServiceException}，
     * 防止普通管理员越权修改其他租户的 SSO 配置。</p>
     */
    private String resolveTenantId(SysTenantSsoConfigBo bo) {
        String currentTenant = LoginHelper.getTenantId();
        if (bo != null && StringUtils.isNotBlank(bo.getTenantId())
            && !bo.getTenantId().equals(currentTenant)) {
            if (!LoginHelper.isSuperAdmin()) {
                throw new ServiceException("无权操作其他租户的 SSO 配置");
            }
            return bo.getTenantId();
        }
        return currentTenant;
    }

    /**
     * 发布租户品牌变更事件（平台启用状态可能影响 brand VO 中的 ssoPlatforms 字段）
     */
    private void publishBrandUpdated(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            return;
        }
        try {
            SysTenantVo tenant = tenantService.queryByTenantId(tenantId);
            if (ObjectUtil.isNotNull(tenant) && StringUtils.isNotBlank(tenant.getTenantCode())) {
                eventPublisher.publishEvent(new TenantBrandUpdatedEvent(tenant.getTenantCode()));
            }
        } catch (Exception ex) {
            log.warn("发布 TenantBrandUpdatedEvent 失败 tenantId={}: {}", tenantId, ex.getMessage());
        }
    }

}
