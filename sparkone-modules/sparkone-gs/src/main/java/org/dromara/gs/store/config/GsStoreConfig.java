package org.dromara.gs.store.config;

import org.dromara.gs.store.service.GsStoreUsageChecker;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 门店子域默认 Bean
 *
 * @author jin
 */
@Configuration(proxyBeanMethods = false)
public class GsStoreConfig {

    /**
     * 默认实现：B7 之前没有轮次，门店一律视为未使用。
     * B7 的实现必须是 @Component/@Service（走组件扫描），这样本 Bean 因 @ConditionalOnMissingBean 自动退出；
     * 若两者并存，B7 的实现要加 @Primary，GsStoreServiceImpl 对多个候选也会取 @Primary 或第一个。
     */
    @Bean
    @ConditionalOnMissingBean(GsStoreUsageChecker.class)
    public GsStoreUsageChecker defaultGsStoreUsageChecker() {
        return storeIds -> false;
    }
}
