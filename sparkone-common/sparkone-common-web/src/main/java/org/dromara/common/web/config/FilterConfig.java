package org.dromara.common.web.config;

import jakarta.servlet.DispatcherType;
import org.dromara.common.web.config.properties.XssProperties;
import org.dromara.common.web.filter.DisallowedMethodFilter;
import org.dromara.common.web.filter.PayloadTooLargeFilter;
import org.dromara.common.web.filter.RepeatableFilter;
import org.dromara.common.web.filter.XssFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;

/**
 * Filter配置
 *
 * @author Lion Li
 */
@AutoConfiguration
@EnableConfigurationProperties(XssProperties.class)
public class FilterConfig {

    /**
     * 上传超限时返回 413 的 JSON。必须是最外层，才能接住其他过滤器解析请求体时抛出的异常
     */
    @Bean
    public FilterRegistrationBean<PayloadTooLargeFilter> payloadTooLargeFilterRegistration() {
        FilterRegistrationBean<PayloadTooLargeFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new PayloadTooLargeFilter());
        registration.addUrlPatterns("/*");
        registration.setName("payloadTooLargeFilter");
        registration.setOrder(FilterRegistrationBean.HIGHEST_PRECEDENCE);
        return registration;
    }

    /**
     * 拒绝 CONNECT、TRACE、TRACK
     */
    @Bean
    public FilterRegistrationBean<DisallowedMethodFilter> disallowedMethodFilterRegistration() {
        FilterRegistrationBean<DisallowedMethodFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new DisallowedMethodFilter());
        registration.addUrlPatterns("/*");
        registration.setName("disallowedMethodFilter");
        registration.setOrder(FilterRegistrationBean.HIGHEST_PRECEDENCE + 1);
        return registration;
    }

    @Bean
    @ConditionalOnProperty(value = "xss.enabled", havingValue = "true")
    public FilterRegistrationBean<XssFilter> xssFilterRegistration() {
        FilterRegistrationBean<XssFilter> registration = new FilterRegistrationBean<>();
        registration.setDispatcherTypes(DispatcherType.REQUEST);
        registration.setFilter(new XssFilter());
        registration.addUrlPatterns("/*");
        registration.setName("xssFilter");
        registration.setOrder(FilterRegistrationBean.HIGHEST_PRECEDENCE + 1);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<RepeatableFilter> someFilterRegistration() {
        FilterRegistrationBean<RepeatableFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new RepeatableFilter());
        registration.addUrlPatterns("/*");
        registration.setName("repeatableFilter");
        registration.setOrder(FilterRegistrationBean.LOWEST_PRECEDENCE);
        return registration;
    }

}
