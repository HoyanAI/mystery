package org.dromara.web.config;

import org.dromara.web.controller.AuthControllerGrantTypeAccess;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 访问员与后台用户的接口隔离（06 方案 G1），以及授权类型精确匹配
 */
@Tag("dev")
@Tag("prod")
class VisitorAccessInterceptorTest {

    @Test
    void visitorOnlyReachesVisitorAndAuthPaths() {
        assertTrue(VisitorAccessInterceptor.allowed(true, "/gs/m/profile"));
        assertTrue(VisitorAccessInterceptor.allowed(true, "/auth/logout"));
        assertFalse(VisitorAccessInterceptor.allowed(true, "/auth/unlock/1"));
        assertTrue(VisitorAccessInterceptor.allowed(true, "/error"));
        assertFalse(VisitorAccessInterceptor.allowed(true, "/system/user/list"));
        assertFalse(VisitorAccessInterceptor.allowed(true, "/gs/store/list"));
        assertFalse(VisitorAccessInterceptor.allowed(true, "/resource/sse"));
    }

    @Test
    void backOfficeUsersCannotReachVisitorPaths() {
        assertFalse(VisitorAccessInterceptor.allowed(false, "/gs/m/profile"));
        assertTrue(VisitorAccessInterceptor.allowed(false, "/system/user/list"));
        assertTrue(VisitorAccessInterceptor.allowed(false, "/gs/store/list"));
    }

    @Test
    void grantTypesMatchExactly() {
        assertTrue(AuthControllerGrantTypeAccess.has("password,social", "password"));
        assertTrue(AuthControllerGrantTypeAccess.has("visitor_password,visitor_sms", "visitor_sms"));
        // 以前用包含判断，这两种都会误通过
        assertFalse(AuthControllerGrantTypeAccess.has("visitor_password,visitor_sms", "password"));
        assertFalse(AuthControllerGrantTypeAccess.has("visitor_password,visitor_sms", "sms"));
        assertFalse(AuthControllerGrantTypeAccess.has("password,social", "visitor_password"));
        assertFalse(AuthControllerGrantTypeAccess.has(null, "password"));
    }

    @Test
    void preHandleUsesNormalizedPath() throws Exception {
        try (org.mockito.MockedStatic<org.dromara.common.satoken.utils.LoginHelper> login =
                 org.mockito.Mockito.mockStatic(org.dromara.common.satoken.utils.LoginHelper.class)) {
            login.when(org.dromara.common.satoken.utils.LoginHelper::isLogin).thenReturn(true);
            login.when(org.dromara.common.satoken.utils.LoginHelper::getUserType)
                .thenReturn(org.dromara.common.core.enums.UserType.SYS_USER);
            VisitorAccessInterceptor interceptor = new VisitorAccessInterceptor();
            // 后台用户用变形路径访问访问员端接口，都要被拦下
            for (String uri : new String[]{"/gs/m/profile", "/gs;x/m/profile", "/gs//m/profile", "/%67s/m/profile"}) {
                org.springframework.mock.web.MockHttpServletRequest request =
                    new org.springframework.mock.web.MockHttpServletRequest("GET", uri);
                org.springframework.mock.web.MockHttpServletResponse response =
                    new org.springframework.mock.web.MockHttpServletResponse();
                assertFalse(interceptor.preHandle(request, response, null), uri);
                org.junit.jupiter.api.Assertions.assertEquals(403, response.getStatus(), uri);
            }
            login.when(org.dromara.common.satoken.utils.LoginHelper::getUserType)
                .thenReturn(org.dromara.common.core.enums.UserType.VISITOR);
            for (String uri : new String[]{"/system/user/list", "/auth/unlock/1", "/auth/binding/wecom"}) {
                org.springframework.mock.web.MockHttpServletResponse response =
                    new org.springframework.mock.web.MockHttpServletResponse();
                assertFalse(interceptor.preHandle(new org.springframework.mock.web.MockHttpServletRequest("GET", uri), response, null), uri);
            }
            assertTrue(interceptor.preHandle(new org.springframework.mock.web.MockHttpServletRequest("POST", "/auth/logout"),
                new org.springframework.mock.web.MockHttpServletResponse(), null));
        }
    }
}
