package org.dromara.common.web.core;

import org.springframework.web.servlet.LocaleResolver;
import org.springframework.util.StringUtils;
import org.springframework.http.HttpHeaders;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;

/**
 * 获取请求头国际化信息
 *
 * @author Lion Li
 */
public class I18nLocaleResolver implements LocaleResolver {

    @Override
    public Locale resolveLocale(HttpServletRequest httpServletRequest) {
        String language = httpServletRequest.getHeader("content-language");
        // 保留现有客户端头优先级，同时兼容标准语言标签及 Accept-Language。
        if (StringUtils.hasText(language)) {
            return StringUtils.parseLocale(language);
        }
        return httpServletRequest.getHeader(HttpHeaders.ACCEPT_LANGUAGE) == null
            ? Locale.getDefault() : httpServletRequest.getLocale();
    }

    @Override
    public void setLocale(HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse, Locale locale) {

    }
}
