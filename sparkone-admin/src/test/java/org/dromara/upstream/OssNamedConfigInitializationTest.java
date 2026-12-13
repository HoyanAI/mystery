package org.dromara.upstream;

import cn.hutool.extra.spring.SpringUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.dromara.common.oss.core.OssClient;
import org.dromara.common.oss.exception.OssException;
import org.dromara.common.oss.factory.OssFactory;
import org.dromara.common.redis.utils.CacheUtils;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;

/** 指定配置的首个访问也需要加载持久化 OSS 配置。 */
@Tag("local")
@Tag("dev")
@Tag("test")
@Tag("prod")
class OssNamedConfigInitializationTest {

    @Test
    void initializesNamedConfigBeforeReadingColdCache() {
        Object previous = ReflectionTestUtils.getField(OssFactory.class, "initialized");
        ReflectionTestUtils.setField(OssFactory.class, "initialized", false);
        Object previousBeanFactory = ReflectionTestUtils.getField(SpringUtil.class, "beanFactory");
        ConfigInitializer initializer = new ConfigInitializer();
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("sysOssConfigServiceImpl", initializer);
        beanFactory.registerSingleton("cacheManager", new ConcurrentMapCacheManager());
        beanFactory.registerSingleton("objectMapper", new ObjectMapper());
        new SpringUtil().postProcessBeanFactory(beanFactory);
        String configJson = """
            {"accessKey":"qa","secretKey":"qa","bucketName":"qa"}
            """;
        try (var cache = mockStatic(CacheUtils.class);
             var clients = mockConstruction(OssClient.class)) {
            cache.when(() -> CacheUtils.get(anyString(), anyString())).thenAnswer(invocation -> {
                if (initializer.calls == 0) throw new OssException("cold cache");
                return configJson;
            });

            OssClient client = OssFactory.instance("qa-cold-cache-regression");

            assertEquals(1, initializer.calls);
            assertSame(clients.constructed().getFirst(), client);
        } finally {
            ReflectionTestUtils.setField(OssFactory.class, "initialized", previous);
            ReflectionTestUtils.setField(SpringUtil.class, "beanFactory", previousBeanFactory);
            java.util.Map<?, ?> clients = (java.util.Map<?, ?>) ReflectionTestUtils.getField(OssFactory.class, "CLIENT_CACHE");
            clients.remove("qa-cold-cache-regression");
        }
    }

    public static class ConfigInitializer {
        private int calls;

        public void init() {
            calls++;
        }
    }
}
