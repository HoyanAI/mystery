package org.dromara.common.web.filter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/**
 * 拒绝 CONNECT、TRACE、TRACK 三个不安全的 HTTP 方法，返回 405。
 * <p>
 * 原先由 Undertow 的 DisallowedMethodsHandler 实现。Spring Boot 4 不再支持 Undertow，
 * 改为与容器无关的过滤器，换容器时不用再迁一次。
 */
public class DisallowedMethodFilter implements Filter {

    static final Set<String> DISALLOWED = Set.of("CONNECT", "TRACE", "TRACK");

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
        throws IOException, ServletException {
        if (request instanceof HttpServletRequest http
            && DISALLOWED.contains(http.getMethod().toUpperCase(Locale.ROOT))) {
            ((HttpServletResponse) response).sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }
        chain.doFilter(request, response);
    }
}
