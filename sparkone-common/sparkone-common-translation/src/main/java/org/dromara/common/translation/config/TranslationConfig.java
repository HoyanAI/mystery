package org.dromara.common.translation.config;

import org.dromara.common.translation.annotation.TranslationType;
import org.dromara.common.translation.core.TranslationInterface;
import org.dromara.common.translation.core.handler.TranslationBeanSerializerModifier;
import org.dromara.common.translation.core.handler.TranslationHandler;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.module.SimpleModule;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 翻译模块配置类
 *
 * @author Lion Li
 */
@Slf4j
@AutoConfiguration(before = JacksonAutoConfiguration.class)
public class TranslationConfig {

    @Autowired
    private List<TranslationInterface<?>> list;

    @PostConstruct
    public void init() {
        Map<String, TranslationInterface<?>> map = new HashMap<>(list.size());
        for (TranslationInterface<?> trans : list) {
            if (trans.getClass().isAnnotationPresent(TranslationType.class)) {
                TranslationType annotation = trans.getClass().getAnnotation(TranslationType.class);
                map.put(annotation.type(), trans);
            } else {
                log.warn(trans.getClass().getName() + " 翻译实现类未标注 TranslationType 注解!");
            }
        }
        TranslationHandler.TRANSLATION_MAPPER.putAll(map);
    }

    /**
     * 注册翻译用的 Bean 序列化修改器。
     * <p>
     * Jackson 3 的 ObjectMapper 不可变，不能再在启动后 setSerializerFactory，
     * 改为声明模块，由 Boot 构建全局 JsonMapper 时装配。
     * 必须是 static：否则创建 JsonMapper 时要先实例化本配置类，连带提前创建所有翻译实现（注入的 list），
     * 一旦某个实现依赖 JsonMapper 就会循环依赖。
     */
    @Bean
    public static JacksonModule translationJacksonModule() {
        return new SimpleModule("sparkone-translation")
            .setSerializerModifier(new TranslationBeanSerializerModifier());
    }

}
