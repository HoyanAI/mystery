package org.dromara.web.controller;

import cn.dev33.satoken.annotation.SaIgnore;
import cn.hutool.core.util.StrUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.filter.TenantResolveFilter;
import org.dromara.web.domain.vo.TenantBrandVo;
import org.dromara.web.service.TenantBrandService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户品牌 / 登录方式查询入口（登录页使用）
 *
 * @author SparkOne
 */
@RestController
@RequiredArgsConstructor
public class TenantBrandController {

    private final TenantBrandService tenantBrandService;

    /**
     * 根据 {@link TenantResolveFilter#HEADER_NAME} 请求头返回租户品牌信息。
     */
    @SaIgnore
    @GetMapping("/tenant/brand")
    public R<TenantBrandVo> brand(HttpServletRequest request) {
        // 优先取 filter 已经决定的"本次请求生效 code"（覆盖 dev profile 下的 query/默认兜底链路），
        // 缺失时再读原始 header；两者都没有 → 视为该域名未配置任何租户
        Object attr = request.getAttribute(TenantResolveFilter.EFFECTIVE_CODE_ATTR);
        String code = attr instanceof String ? (String) attr : null;
        if (StrUtil.isBlank(code)) {
            code = request.getHeader(TenantResolveFilter.HEADER_NAME);
        }
        if (StrUtil.isBlank(code)) {
            return R.fail(404, "tenant not found");
        }
        TenantBrandVo vo = tenantBrandService.getByCode(code);
        if (vo == null) {
            return R.fail(404, "tenant not found");
        }
        return R.ok(vo);
    }

    /**
     * 返回当前登录用户所属租户的品牌信息（应用内侧边栏使用，需登录）。
     */
    @GetMapping("/system/tenant/current-brand")
    public R<TenantBrandVo> currentBrand() {
        String tenantId = LoginHelper.getTenantId();
        if (StrUtil.isBlank(tenantId)) {
            return R.fail(404, "tenant not found");
        }
        TenantBrandVo vo = tenantBrandService.getByTenantId(tenantId);
        if (vo == null) {
            return R.fail(404, "tenant not found");
        }
        return R.ok(vo);
    }
}
