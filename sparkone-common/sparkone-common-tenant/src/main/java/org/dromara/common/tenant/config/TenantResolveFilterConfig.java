package org.dromara.common.tenant.config;

import org.dromara.common.tenant.filter.TenantResolveFilter;
import org.dromara.common.tenant.resolver.TenantResolver;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * 租户解析过滤器自动装配
 *
 * @author SparkOne
 */
@AutoConfiguration
@ConditionalOnBean(TenantResolver.class)
public class TenantResolveFilterConfig {

    @Bean
    public FilterRegistrationBean<TenantResolveFilter> tenantResolveFilter(TenantResolver resolver, Environment environment) {
        FilterRegistrationBean<TenantResolveFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new TenantResolveFilter(resolver, environment));
        registration.addUrlPatterns("/*");
        registration.setName("tenantResolveFilter");
        // 位于 Sa-Token 认证过滤器之后、具体业务 Controller 之前
        registration.setOrder(FilterRegistrationBean.LOWEST_PRECEDENCE - 100);
        return registration;
    }
}
