package org.dromara.common.tenant.filter;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.common.tenant.resolver.TenantResolver;
import org.springframework.core.env.Environment;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 租户解析过滤器
 * <p>
 * 依据请求头 {@link #HEADER_NAME} / 兜底参数 {@link #PARAM_NAME} 解析租户短代码，
 * 借助 {@link TenantResolver} 将 code 转换为 tenantId，并注入到
 * {@link TenantHelper} 动态租户上下文。开发环境支持 param + 默认 code 兜底。
 *
 * @author SparkOne
 */
@Slf4j
public class TenantResolveFilter extends OncePerRequestFilter {

    /** 前端主动携带的租户短代码 HTTP 头（用于域名租户解析） */
    public static final String HEADER_NAME = "X-Tenant-Code";

    /** 超级管理员动态切换租户的 HTTP 头（Per-Request 生效） */
    public static final String DYNAMIC_HEADER_NAME = "X-Tenant-Dynamic";

    /** filter 决定的"本次请求生效 code"写入 request attribute 的 key，供下游 controller 读取 */
    public static final String EFFECTIVE_CODE_ATTR = "sparkone.tenant.effective-code";

    /** 开发环境下兜底查询参数名 */
    public static final String PARAM_NAME = "tenant";

    /** 开发环境默认租户 code 配置 key */
    public static final String DEV_DEFAULT_CODE_PROPERTY = "sparkone.dev.default-tenant-code";

    private static final String DEV_DEFAULT_CODE_FALLBACK = "root";

    private static final String DEV_PROFILE_KEYWORD = "dev";

    private final TenantResolver resolver;

    private final Environment environment;

    public TenantResolveFilter(TenantResolver resolver, Environment environment) {
        this.resolver = resolver;
        this.environment = environment;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // 1. 解析域名租户 code
        String code = request.getHeader(HEADER_NAME);
        if (StrUtil.isBlank(code) && isDevProfile()) {
            // 只从查询串取，不用 getParameter：后者会让 Tomcat 解析整个 multipart 请求体，
            // 上传超限时异常会在过滤器里抛出，绕过 Spring 的 413 处理
            code = queryParam(request.getQueryString(), PARAM_NAME);
            if (StrUtil.isBlank(code)) {
                code = environment.getProperty(DEV_DEFAULT_CODE_PROPERTY, DEV_DEFAULT_CODE_FALLBACK);
            }
        }

        String domainTenantId = null;
        if (StrUtil.isNotBlank(code)) {
            domainTenantId = resolver.resolveTenantIdByCode(code);
            if (StrUtil.isBlank(domainTenantId)) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND, "tenant not found");
                return;
            }
            // 暴露给下游 controller，避免 controller 重复实现 dev profile 兜底链路
            request.setAttribute(EFFECTIVE_CODE_ATTR, code);
        }

        // 2. 已登录：域名租户与 JWT 登录租户一致性校验
        if (StpUtil.isLogin() && StrUtil.isNotBlank(domainTenantId)) {
            String loginTenantId = LoginHelper.getTenantId();
            if (StrUtil.isNotBlank(loginTenantId) && !loginTenantId.equals(domainTenantId)) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "tenant mismatch");
                return;
            }
        }

        // 3. 决定本次请求生效的动态租户：
        //    - 已登录超管，或默认租户下持有切换权限的内部员工：允许通过 X-Tenant-Dynamic 头覆盖租户（Per-Request）
        //    - 匿名请求：以域名租户为上下文（供 /tenant/brand 等公共接口使用）
        String effectiveDynamic = null;
        if (StpUtil.isLogin()) {
            String override = request.getHeader(DYNAMIC_HEADER_NAME);
            if (StrUtil.isNotBlank(override) && !TenantHelper.isValidTenantId(override)) {
                // 动态租户会拼进 SQL，格式不对的一律忽略
                log.warn("忽略格式不合法的 {}：userId={}", DYNAMIC_HEADER_NAME, LoginHelper.getUserId());
            } else if (StrUtil.isNotBlank(override) && TenantHelper.canSwitchTenant()) {
                effectiveDynamic = override;
                log.debug("Dynamic tenant override: userId={}, tenantId={}", LoginHelper.getUserId(), override);
            }
        } else if (StrUtil.isNotBlank(domainTenantId)) {
            effectiveDynamic = domainTenantId;
            log.debug("Anonymous request dynamic tenant from domain: code={}, tenantId={}", code, domainTenantId);
        }

        // 4. 仅 ThreadLocal 生效，finally 仅清 ThreadLocal，绝不触 Redis/SaStorage
        if (StrUtil.isNotBlank(effectiveDynamic)) {
            TenantHelper.setDynamic(effectiveDynamic);
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            if (StrUtil.isNotBlank(effectiveDynamic)) {
                TenantHelper.clearDynamicLocal();
            }
        }
    }

    private boolean isDevProfile() {
        String[] profiles = environment.getActiveProfiles();
        if (profiles == null || profiles.length == 0) {
            return false;
        }
        for (String profile : profiles) {
            if (profile != null && profile.toLowerCase().contains(DEV_PROFILE_KEYWORD)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 从查询串里取参数值，不读取请求体。取不到返回 null。
     */
    static String queryParam(String queryString, String name) {
        if (StrUtil.isBlank(queryString)) {
            return null;
        }
        for (String pair : queryString.split("&")) {
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            try {
                if (name.equals(java.net.URLDecoder.decode(key, java.nio.charset.StandardCharsets.UTF_8))) {
                    return eq < 0 ? "" : java.net.URLDecoder.decode(pair.substring(eq + 1), java.nio.charset.StandardCharsets.UTF_8);
                }
            } catch (IllegalArgumentException e) {
                // 非法的百分号编码（如 %zz）跳过这一对，与 getParameter 的容错行为一致
            }
        }
        return null;
    }

}
