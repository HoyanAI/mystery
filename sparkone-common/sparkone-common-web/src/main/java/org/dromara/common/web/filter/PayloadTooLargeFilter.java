package org.dromara.common.web.filter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * 请求体超过上传上限时，统一返回 413 和 JSON。
 * <p>
 * Tomcat 在第一次调用 {@code getParameter} 时就会解析 multipart 请求体，并按
 * {@code spring.servlet.multipart} 的上限抛异常。Sa-Token 取令牌（开启了 is-read-body）、
 * 过滤器里判断登录状态都会触发它，这时异常发生在 DispatcherServlet 之前，
 * 全局异常处理器接不到，客户端只会拿到 500。
 * 原先由 Undertow 的初始处理链兜底，Spring Boot 4 不再支持 Undertow，改为本过滤器，
 * 必须排在所有过滤器最前面。
 */
public class PayloadTooLargeFilter implements Filter {

    /** 与 GlobalExceptionHandler 处理 MaxUploadSizeExceededException 时的返回一致 */
    static final String BODY = "{\"code\":413,\"msg\":\"上传文件或请求大小超过允许的限制\",\"data\":null}";

    /** Tomcat 内置 fileupload 的超限异常，按类名匹配，不依赖具体容器的类 */
    private static final Set<String> SIZE_LIMIT_EXCEPTIONS = Set.of(
        "SizeLimitExceededException", "FileSizeLimitExceededException", "FileCountLimitExceededException");

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
        throws IOException, ServletException {
        try {
            chain.doFilter(request, response);
        } catch (RuntimeException | ServletException | IOException e) {
            if (!isSizeLimitExceeded(e) || response.isCommitted()) {
                throw e;
            }
            HttpServletResponse http = (HttpServletResponse) response;
            // reset 而不是 resetBuffer：清掉内层可能已设置的 Content-Length 等响应头
            http.reset();
            http.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            http.setContentType("application/json;charset=UTF-8");
            byte[] body = BODY.getBytes(StandardCharsets.UTF_8);
            http.setContentLength(body.length);
            try {
                http.getOutputStream().write(body);
            } catch (IllegalStateException alreadyUsedWriter) {
                // 内层已经调用过 getWriter，只能继续用 Writer 输出
                http.getWriter().write(BODY);
            }
        }
    }

    static boolean isSizeLimitExceeded(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof MaxUploadSizeExceededException
                || SIZE_LIMIT_EXCEPTIONS.contains(t.getClass().getSimpleName())) {
                return true;
            }
        }
        return false;
    }
}
