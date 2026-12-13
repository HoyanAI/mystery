package org.dromara.upstream;

import org.dromara.common.web.core.I18nLocaleResolver;
import org.dromara.common.web.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

@Tag("dev")
@Tag("prod")
class QaSupportRegressionTest {
    private final I18nLocaleResolver resolver = new I18nLocaleResolver();

    @Test void standardLanguageHeaderUsesPreferredLocale() {
        var request = new MockHttpServletRequest();
        request.addHeader("Accept-Language", "en-US,en;q=0.8,zh-CN;q=0.5");
        assertEquals(Locale.US, resolver.resolveLocale(request));
    }

    @Test void existingClientHeaderKeepsPrecedenceAndSupportsHyphens() {
        var request = new MockHttpServletRequest();
        request.addHeader("content-language", "zh_CN");
        request.addHeader("Accept-Language", "en-US");
        assertEquals(Locale.CHINA, resolver.resolveLocale(request));
        request.removeHeader("content-language");
        request.addHeader("content-language", "en-US");
        assertEquals(Locale.US, resolver.resolveLocale(request));
    }

    @Test void languageOnlyHeaderDoesNotCrash() {
        var request = new MockHttpServletRequest();
        request.addHeader("content-language", "en");
        assertEquals(Locale.ENGLISH, resolver.resolveLocale(request));
    }

    @Test void multipartFileLimitHasExplicitError() {
        var result = new GlobalExceptionHandler().handleMaxUploadSizeExceeded(
            new org.springframework.web.multipart.MaxUploadSizeExceededException(1024));
        assertEquals(413, result.getCode());
        assertTrue(result.getMsg().contains("超过"));
    }
}
