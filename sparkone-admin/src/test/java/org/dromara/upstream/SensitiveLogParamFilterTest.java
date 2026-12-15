package org.dromara.upstream;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.dromara.common.web.filter.RepeatedlyRequestWrapper;
import org.dromara.common.web.handler.GlobalExceptionHandler;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.dromara.common.log.aspect.LogAspect;
import org.dromara.common.web.interceptor.PlusWebInvokeTimeInterceptor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.dromara.common.core.constant.SystemConstants;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S-03 / S-04：访问日志与操作日志不得输出 password 等敏感参数。
 */
@Tag("dev")
@Tag("prod")
class SensitiveLogParamFilterTest {

    @BeforeAll
    static void initSpring() {
        // JsonUtils 持有静态 ObjectMapper（从 Spring 取），这里放一个最小上下文
        GenericApplicationContext ctx = new GenericApplicationContext();
        ctx.getBeanFactory().registerSingleton("objectMapper", new ObjectMapper());
        ctx.refresh();
        org.dromara.common.core.utils.SpringUtils holder = new org.dromara.common.core.utils.SpringUtils();
        holder.setApplicationContext(ctx);
        // Hutool SpringUtil 优先用静态 beanFactory；同 JVM 里其他测试可能留下了失败的上下文，这里显式覆盖
        holder.postProcessBeanFactory(ctx.getBeanFactory());
    }

    private static String argsToString(Object[] args, String... exclude) {
        return ReflectionTestUtils.invokeMethod(new LogAspect(), "argsArrayToString", args, exclude);
    }

    @Test
    void logAspectStripsPasswordFromObjectArg() {
        String s = argsToString(new Object[]{Map.of("userName", "bob", "password", "secret1", "newPassword", "secret2")}, new String[0]);
        assertTrue(s.contains("bob"));
        assertFalse(s.contains("secret1"));
        assertFalse(s.contains("secret2"));
    }

    @Test
    void logAspectStripsPasswordFromListArg() {
        List<Map<String, String>> list = List.of(
            Map.of("userName", "a", "password", "pw-a"),
            Map.of("userName", "b", "oldPassword", "pw-b", "confirmPassword", "pw-c"));
        String s = argsToString(new Object[]{list}, new String[0]);
        assertTrue(s.contains("\"a\"") && s.contains("\"b\""));
        assertFalse(s.contains("pw-a"));
        assertFalse(s.contains("pw-b"));
        assertFalse(s.contains("pw-c"));
    }

    @Test
    void logAspectHonoursCustomExclude() {
        String s = argsToString(new Object[]{Map.of("userName", "a", "idCard", "X123")}, new String[]{"idCard"});
        assertFalse(s.contains("X123"));
    }

    @Test
    void interceptorRemovesNestedSensitiveFields() throws Exception {
        ObjectMapper om = new ObjectMapper();
        JsonNode root = om.readTree("{\"username\":\"u\",\"password\":\"p1\",\"nested\":{\"newPassword\":\"p2\",\"ok\":1},"
            + "\"arr\":[{\"confirmPassword\":\"p3\",\"x\":2},{\"oldPassword\":\"p4\"}]}");
        ReflectionTestUtils.invokeMethod(new PlusWebInvokeTimeInterceptor(), "removeSensitiveFields", root, SystemConstants.EXCLUDE_PROPERTIES);
        String out = root.toString();
        assertTrue(out.contains("\"username\":\"u\""));
        assertTrue(out.contains("\"ok\":1"));
        assertTrue(out.contains("\"x\":2"));
        for (String secret : new String[]{"p1", "p2", "p3", "p4"}) {
            assertFalse(out.contains(secret), secret);
        }
    }

    @Test
    void interceptorPreHandleDoesNotFailOnInvalidJsonOrBlankBody() throws Exception {
        PlusWebInvokeTimeInterceptor interceptor = new PlusWebInvokeTimeInterceptor();
        for (String body : new String[]{"{not json", ""}) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/login");
            req.setContentType("application/json");
            req.setContent(body.getBytes());
            assertTrue(interceptor.preHandle(req, new MockHttpServletResponse(), new Object()));
        }
        assertTrue(java.util.Arrays.asList(SystemConstants.EXCLUDE_PROPERTIES).contains("password"));
    }

    @Test
    void clientSecretIsRemovedFromAuditAndRequestLogs() throws Exception {
        for (String field : List.of("clientSecret", "accessKey", "secretKey", "appSecret")) {
            String audit = argsToString(new Object[]{Map.of("clientKey", "qa-client", field, "qa-secret-value")});
            assertTrue(audit.contains("qa-client"));
            assertFalse(audit.contains("qa-secret-value"), field);
            JsonNode root = new ObjectMapper().readTree("{\"clientKey\":\"qa-client\",\"nested\":{\"" + field + "\":\"qa-secret-value\"}}");
            ReflectionTestUtils.invokeMethod(new PlusWebInvokeTimeInterceptor(), "removeSensitiveFields", root, SystemConstants.EXCLUDE_PROPERTIES);
            assertFalse(root.toString().contains("qa-secret-value"), field);
            assertTrue(root.toString().contains("qa-client"));
        }
    }

    @Test
    void smsCodeIsRemovedFromRegistrationAndLoginLogs() throws Exception {
        var interceptor = new PlusWebInvokeTimeInterceptor();
        Logger logger = (Logger) LoggerFactory.getLogger(PlusWebInvokeTimeInterceptor.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            for (String path : List.of("/gs/m/auth/register", "/auth/login")) {
                var request = new MockHttpServletRequest("POST", path);
                request.setContentType("application/json");
                request.setContent("{\"mobile\":\"qa-user\",\"smsCode\":\"qa-marker\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                var response = new MockHttpServletResponse();
                interceptor.preHandle(new RepeatedlyRequestWrapper(request, response), response, this);
                interceptor.afterCompletion(request, response, this, null);
                assertTrue(appender.list.stream().anyMatch(event -> event.getFormattedMessage().contains(path)
                    && event.getFormattedMessage().contains("qa-user")));
            }
            assertTrue(appender.list.stream().noneMatch(event -> event.getFormattedMessage().contains("qa-marker")));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void validationLogsOmitRejectedValueButKeepClientMessage() throws Exception {
        String message = "密码长度必须介于 6 和 20 之间";
        var errors = new BeanPropertyBindingResult(new Object(), "register");
        errors.addError(new FieldError("register", "password", "qa-marker", false, null, null, message));
        var handler = new GlobalExceptionHandler();
        var method = GlobalExceptionHandler.class.getMethod("handleBindException", BindException.class);
        var invalid = new MethodArgumentNotValidException(new MethodParameter(method, 0), errors);
        Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertEquals(message, handler.handleMethodArgumentNotValidException(invalid).getMsg());
            assertEquals(message, handler.handleBindException(new BindException(errors)).getMsg());
            assertFalse(appender.list.isEmpty());
            assertTrue(appender.list.stream().noneMatch(event -> event.getFormattedMessage().contains("qa-marker")));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
