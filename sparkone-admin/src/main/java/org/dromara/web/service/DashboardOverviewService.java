package org.dromara.web.service;

import cn.hutool.core.util.StrUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.system.domain.vo.SysTenantVo;
import org.dromara.system.service.ISysTenantService;
import org.dromara.web.domain.vo.DashboardOverviewVo;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.function.Supplier;

/**
 * 仪表盘总览聚合服务。
 * <p>
 * 只统计系统级数据（租户品牌、用户数、活跃用户数）。
 * 单个 KPI 失败不会影响其它 KPI 的返回（降级为 0）。
 *
 * @author SparkOne
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardOverviewService {

    private final ISysTenantService sysTenantService;
    private final JdbcTemplate jdbcTemplate;

    /**
     * 基于当前登录上下文构建总览。
     * <p>
     * 优先读 {@link TenantHelper#getTenantId()}（含超管 Per-Request dynamic 切换），
     * 确保超管切换视角时 Dashboard 数据随之切换。
     * <p>
     * 本服务的 SQL 走 {@link JdbcTemplate}（不经过 MyBatis 拦截器），
     * 因此必须在 SQL 里显式携带 {@code tenant_id = ?} 过滤，不能依赖 TenantHelper 上下文。
     */
    public DashboardOverviewVo buildForCurrentTenant() {
        String tenantId = TenantHelper.getTenantId();
        if (StrUtil.isBlank(tenantId)) {
            throw new ServiceException("当前登录上下文缺少租户信息");
        }

        DashboardOverviewVo vo = new DashboardOverviewVo();
        vo.setTenantId(tenantId);

        // 品牌信息：查 sys_tenant 自身记录；跨 dynamic 时可能被租户拦截器过滤，用 ignore 包裹
        safeRun("brand", () -> {
            SysTenantVo tenant = TenantHelper.ignore(() -> sysTenantService.queryByTenantId(tenantId));
            if (tenant != null) {
                vo.setBrandName(tenant.getBrandName());
                vo.setLogoUrl(tenant.getLogoUrl());
            }
            return null;
        });

        vo.setUserCount(safeCount("userCount", () -> jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM sys_user WHERE del_flag = '0' AND tenant_id = ?",
            Long.class, tenantId)));

        vo.setActiveUserCount(safeCount("activeUserCount", () -> jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM sys_user WHERE del_flag = '0' AND login_date >= CURRENT_TIMESTAMP - INTERVAL '7 days' AND tenant_id = ?",
            Long.class, tenantId)));

        return vo;
    }

    /* -------------- graceful degradation helpers -------------- */

    private Long safeCount(String kpi, Supplier<Long> supplier) {
        try {
            Long v = supplier.get();
            return v == null ? 0L : v;
        } catch (Exception e) {
            log.warn("dashboard KPI [{}] failed: {}", kpi, e.getMessage());
            return 0L;
        }
    }

    private <T> T safeRun(String kpi, Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (Exception e) {
            log.warn("dashboard KPI [{}] failed: {}", kpi, e.getMessage());
            return null;
        }
    }
}
