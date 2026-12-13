package org.dromara.web.config;

import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.common.tenant.exception.TenantException;
import org.dromara.system.domain.vo.SysTenantVo;
import org.dromara.system.service.ISysTenantService;
import org.dromara.web.service.SysLoginService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("dev")
@Tag("prod")
class TenantSessionInterceptorTest {
    @Test void disabledAndExpiredSessionsAreRejectedThenRecoverWithTheSameIdentity() {
        var tenants = mock(ISysTenantService.class);
        var service = new SysLoginService(tenants, null, null, null, null, null, null);
        var interceptor = new TenantSessionInterceptor(service);
        var tenant = new SysTenantVo(); tenant.setStatus("0");
        when(tenants.queryByTenantId("qa-session")).thenReturn(tenant);
        var request = new MockHttpServletRequest(); var response = new MockHttpServletResponse();
        try (var login = mockStatic(LoginHelper.class); var helper = mockStatic(TenantHelper.class)) {
            login.when(LoginHelper::isLogin).thenReturn(true);
            login.when(LoginHelper::getTenantId).thenReturn("qa-session");
            helper.when(TenantHelper::isEnable).thenReturn(true);
            assertTrue(interceptor.preHandle(request, response, new Object()));
            tenant.setStatus("1");
            assertThrows(TenantException.class, () -> interceptor.preHandle(request, response, new Object()));
            tenant.setStatus("0"); tenant.setExpireTime(new Date(System.currentTimeMillis() - 1000));
            assertThrows(TenantException.class, () -> interceptor.preHandle(request, response, new Object()));
            tenant.setExpireTime(new Date(System.currentTimeMillis() + 60000));
            assertTrue(interceptor.preHandle(request, response, new Object()));
        }
    }

    @Test void anonymousAndDefaultTenantTrafficRemainAvailable() {
        var service = mock(SysLoginService.class);
        var interceptor = new TenantSessionInterceptor(service);
        try (var login = mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::isLogin).thenReturn(false);
            assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), new Object()));
            verifyNoInteractions(service);
        }
    }
}
