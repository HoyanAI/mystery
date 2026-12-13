package org.dromara.common.web.filter;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 替代 Undertow 定制的两个过滤器：上传超限返回 413 JSON、拒绝不安全的 HTTP 方法。
 */
@Tag("dev")
@Tag("prod")
class WebGuardFilterTest {

    /** 模拟 Tomcat 内置 fileupload 的超限异常（按类名识别） */
    static class SizeLimitExceededException extends Exception {
        SizeLimitExceededException() {
            super("the request was rejected because its size exceeds the configured maximum");
        }
    }

    @Test
    void oversizedMultipartBecomes413Json() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> {
            throw new IllegalStateException(new SizeLimitExceededException());
        };
        new PayloadTooLargeFilter().doFilter(new MockHttpServletRequest("POST", "/upload"), response, chain);
        assertEquals(413, response.getStatus());
        assertEquals(PayloadTooLargeFilter.BODY, response.getContentAsString());
    }

    @Test
    void writes413EvenIfWriterWasAlreadyUsed() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> {
            res.setContentLength(5);
            res.getWriter();
            throw new IllegalStateException(new SizeLimitExceededException());
        };
        new PayloadTooLargeFilter().doFilter(new MockHttpServletRequest("POST", "/upload"), response, chain);
        assertEquals(413, response.getStatus());
        assertEquals(PayloadTooLargeFilter.BODY, response.getContentAsString());
    }

    @Test
    void otherExceptionsPropagate() {
        FilterChain chain = (req, res) -> {
            throw new IllegalStateException("boom");
        };
        assertThrows(IllegalStateException.class, () -> new PayloadTooLargeFilter()
            .doFilter(new MockHttpServletRequest("POST", "/x"), new MockHttpServletResponse(), chain));
        assertFalse(PayloadTooLargeFilter.isSizeLimitExceeded(new RuntimeException(new RuntimeException("x"))));
        assertTrue(PayloadTooLargeFilter.isSizeLimitExceeded(
            new org.springframework.web.multipart.MaxUploadSizeExceededException(1)));
    }

    @Test
    void disallowedMethodsGet405() throws Exception {
        for (String method : new String[]{"TRACE", "TRACK", "CONNECT", "track"}) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();
            new DisallowedMethodFilter().doFilter(new MockHttpServletRequest(method, "/x"), response, chain);
            assertEquals(405, response.getStatus(), method);
            assertEquals(null, chain.getRequest(), method);
        }
        MockFilterChain chain = new MockFilterChain();
        new DisallowedMethodFilter().doFilter(new MockHttpServletRequest("GET", "/x"), new MockHttpServletResponse(), chain);
        assertTrue(chain.getRequest() != null);
    }
}
