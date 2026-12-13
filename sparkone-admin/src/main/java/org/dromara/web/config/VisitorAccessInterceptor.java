package org.dromara.web.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.dromara.common.core.enums.UserType;
import org.dromara.common.satoken.utils.LoginHelper;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;

/**
 * 访问员与后台用户的接口隔离（06 账号与租户方案第 3 节 G1）。
 * <ul>
 *     <li>访问员的令牌只能访问访问员端接口 {@code /gs/m/**}，以及登录、退出等认证接口；</li>
 *     <li>后台用户（员工、客户账号）的令牌不能访问 {@code /gs/m/**}。</li>
 * </ul>
 * 访问员没有租户，后台接口一旦被访问员调用，查询不会带租户条件；这里在入口处先挡掉，
 * 租户级表的兜底见 PlusTenantLineHandler（G2）。只对已登录的请求生效，匿名接口不受影响。
 */
@Configuration
public class VisitorAccessInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    /** 访问员端接口的路径前缀 */
    static final String VISITOR_PATH_PREFIX = "/gs/m/";

    /** 访问员可以调用的认证接口。不放开整个 /auth/：里面还有解锁、第三方绑定等后台用户的接口 */
    static final java.util.Set<String> VISITOR_AUTH_PATHS = java.util.Set.of("/auth/login", "/auth/logout");

    private static final UrlPathHelper PATH_HELPER = new UrlPathHelper();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if (!LoginHelper.isLogin()) {
            return true;
        }
        // 用 Spring 解析后的路径（已解码、去掉 ; 参数、合并 //），与请求映射看到的一致。
        // 直接用 getRequestURI 时，/gs;x/m/... 或 /%67s/m/... 这类写法能绕开前缀判断
        String path = PATH_HELPER.getPathWithinApplication(request);
        boolean visitor = LoginHelper.getUserType() == UserType.VISITOR;
        if (allowed(visitor, path)) {
            return true;
        }
        response.sendError(HttpServletResponse.SC_FORBIDDEN,
            visitor ? "访问员不能访问该接口" : "该接口只供访问员使用");
        return false;
    }

    /**
     * 按用户类型判断路径是否允许
     */
    static boolean allowed(boolean visitor, String path) {
        boolean visitorPath = path.startsWith(VISITOR_PATH_PREFIX);
        if (visitor) {
            return visitorPath || VISITOR_AUTH_PATHS.contains(path) || "/error".equals(path);
        }
        return !visitorPath;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 排在 Sa-Token 的登录校验之后（顺序值更大）：令牌无效时先返回 401，令牌有效再判断能否访问
        registry.addInterceptor(this).addPathPatterns("/**").order(1);
    }
}
