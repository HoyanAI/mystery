package org.dromara.web.config;

import org.dromara.common.core.enums.UserType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.web.service.SysLoginService;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Revalidate the login tenant without revoking recoverable sessions. */
@Configuration
@RequiredArgsConstructor
public class TenantSessionInterceptor implements HandlerInterceptor, WebMvcConfigurer {
    private final SysLoginService loginService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 访问员是平台级账号，没有租户，不做租户会话校验（06 方案 C3）
        if (LoginHelper.isLogin() && LoginHelper.getUserType() != UserType.VISITOR) {
            // Use the authenticated tenant, never a super-admin's temporary tenant override.
            loginService.checkTenant(LoginHelper.getTenantId());
        }
        return true;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/**").excludePathPatterns("/auth/logout").order(1);
    }
}
