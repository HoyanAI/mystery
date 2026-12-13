package org.dromara.system.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.system.domain.SysTenantSsoSyncLog;
import org.dromara.system.domain.vo.SysTenantSsoSyncLogVo;
import org.dromara.system.mapper.SysTenantSsoSyncLogMapper;
import org.dromara.system.service.ITenantSsoSyncLogService;
import org.springframework.stereotype.Service;

/**
 * 租户 SSO 同步日志查询服务实现。
 *
 * @author SparkOne
 */
@Service
@RequiredArgsConstructor
public class TenantSsoSyncLogServiceImpl implements ITenantSsoSyncLogService {

    private final SysTenantSsoSyncLogMapper baseMapper;

    @Override
    public TableDataInfo<SysTenantSsoSyncLogVo> page(String tenantId, String platform, PageQuery pageQuery) {
        if (StrUtil.isBlank(tenantId)) {
            return TableDataInfo.build();
        }
        LambdaQueryWrapper<SysTenantSsoSyncLog> lqw = new LambdaQueryWrapper<SysTenantSsoSyncLog>()
            .eq(SysTenantSsoSyncLog::getTenantId, tenantId)
            .eq(StrUtil.isNotBlank(platform), SysTenantSsoSyncLog::getPlatform, platform)
            .orderByDesc(SysTenantSsoSyncLog::getCreateTime);
        Page<SysTenantSsoSyncLogVo> result = TenantHelper.dynamic(tenantId,
            () -> baseMapper.selectVoPage(pageQuery.build(), lqw));
        return TableDataInfo.build(result);
    }
}
