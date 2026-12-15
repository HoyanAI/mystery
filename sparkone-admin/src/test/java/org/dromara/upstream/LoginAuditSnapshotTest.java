package org.dromara.upstream;

import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.hutool.extra.spring.SpringUtil;
import org.dromara.common.core.constant.Constants;
import org.dromara.common.log.event.LogininforEvent;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.visitor.service.IGsVisitorAuthService;
import org.dromara.system.domain.bo.SysLogininforBo;
import org.dromara.system.domain.vo.SysClientVo;
import org.dromara.system.service.ISysClientService;
import org.dromara.system.service.impl.SysLogininforServiceImpl;
import org.dromara.web.listener.UserActionListener;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationContext;
import org.springframework.context.MessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@Tag("dev")
@Tag("prod")
class LoginAuditSnapshotTest {

    @Test
    void visitorLoginWithoutUserAgentStillPublishesAudit() {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        var visitors = mock(IGsVisitorAuthService.class);
        var context = mock(ApplicationContext.class);
        var params = mock(SaLoginParameter.class);
        when(params.getExtra(LoginHelper.USER_KEY)).thenReturn(42L);
        var previous = RequestContextHolder.getRequestAttributes();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        // 跳过租户回调里的 Redis 写入，只核对登录事件和访问员登录时间更新。
        try (var spring = mockStatic(SpringUtil.class); var tenant = mockStatic(TenantHelper.class)) {
            spring.when(SpringUtil::getApplicationContext).thenReturn(context);
            spring.when(() -> SpringUtil.getBean(MessageSource.class)).thenReturn(mock(MessageSource.class));
            new UserActionListener(null, visitors).doLogin("login", "visitor:42", "qa-token", params);
            verify(context).publishEvent(any(LogininforEvent.class));
            verify(visitors).recordLogin(42L, "127.0.0.1");
        } finally {
            RequestContextHolder.setRequestAttributes(previous);
        }
    }

    @Test
    void recordsLoginWithoutUserAgent() {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        var event = new LogininforEvent();
        event.setStatus(Constants.LOGIN_SUCCESS);
        event.setRequest(request);
        var listener = spy(new SysLogininforServiceImpl(null, null));
        doNothing().when(listener).insertLogininfor(any());
        listener.recordLogininfor(event);

        var saved = ArgumentCaptor.forClass(SysLogininforBo.class);
        verify(listener).insertLogininfor(saved.capture());
        assertEquals(Constants.SUCCESS, saved.getValue().getStatus());
        assertEquals("Unknown", saved.getValue().getBrowser());
        assertEquals("Unknown", saved.getValue().getOs());
    }

    @Test
    void recordsLoginFailureAfterRequestRecycled() {
        var request = new MockHttpServletRequest() {
            @Override
            public String getHeader(String name) {
                if (!isActive()) {
                    throw new IllegalStateException("request recycled");
                }
                return super.getHeader(name);
            }
        };
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0) Firefox/130.0");
        request.addHeader(LoginHelper.CLIENT_KEY, "qa-client");
        var event = new LogininforEvent();
        event.setUsername("qa-visitor");
        event.setStatus(Constants.LOGIN_FAIL);
        event.setMessage("验证码错误");
        event.setRequest(request);
        // 模拟容器在异步监听器执行前回收请求，避免依赖线程调度时机。
        request.invalidate();

        var client = new SysClientVo();
        client.setClientKey("visitor");
        client.setDeviceType("app");
        var clients = mock(ISysClientService.class);
        when(clients.queryByClientId("qa-client")).thenReturn(client);
        var listener = spy(new SysLogininforServiceImpl(null, clients));
        doNothing().when(listener).insertLogininfor(any());
        listener.recordLogininfor(event);

        var saved = ArgumentCaptor.forClass(SysLogininforBo.class);
        verify(listener).insertLogininfor(saved.capture());
        var log = saved.getValue();
        assertEquals("qa-visitor", log.getUserName());
        assertEquals(Constants.FAIL, log.getStatus());
        assertEquals("验证码错误", log.getMsg());
        assertEquals("127.0.0.1", log.getIpaddr());
        assertEquals("Firefox", log.getBrowser());
        assertEquals("visitor", log.getClientKey());
        assertEquals("app", log.getDeviceType());
    }
}
