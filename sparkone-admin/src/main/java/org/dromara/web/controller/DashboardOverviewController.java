package org.dromara.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.web.domain.vo.DashboardOverviewVo;
import org.dromara.web.service.DashboardOverviewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户总览仪表盘。
 *
 * @author SparkOne
 */
@RestController
@RequestMapping("/dashboard")
@RequiredArgsConstructor
@SaCheckLogin
public class DashboardOverviewController {

    private final DashboardOverviewService dashboardOverviewService;

    /**
     * 返回当前租户的仪表盘聚合数据。
     */
    @GetMapping("/overview")
    public R<DashboardOverviewVo> overview() {
        return R.ok(dashboardOverviewService.buildForCurrentTenant());
    }
}
