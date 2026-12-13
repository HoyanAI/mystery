package org.dromara.system.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.dromara.common.core.constant.CacheNames;
import org.dromara.common.core.utils.SpringUtils;
import org.dromara.common.redis.utils.CacheUtils;
import org.dromara.system.domain.SysOssConfig;
import org.dromara.system.mapper.SysOssConfigMapper;
import org.dromara.system.service.ISysOssConfigService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheManagerProxy;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("local")
@Tag("dev")
@Tag("test")
@Tag("prod")
class SysOssConfigInitializationTransactionTest {

    @Test
    void firstUploadCanReadInitializedConfigBeforeCommittingAndAfterRollback() {
        ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager();
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerSingleton("cacheManager", new TransactionAwareCacheManagerProxy(cacheManager));
        beans.registerSingleton("objectMapper", new ObjectMapper().findAndRegisterModules());
        new SpringUtils().postProcessBeanFactory(beans);

        SysOssConfig config = new SysOssConfig();
        config.setConfigKey("aliyun");
        config.setStatus("1");
        config.setBucketName("test-bucket");
        SysOssConfigMapper mapper = mock(SysOssConfigMapper.class);
        when(mapper.selectList()).thenReturn(List.of(config));

        AbstractPlatformTransactionManager manager = new AbstractPlatformTransactionManager() {
            @Override protected Object doGetTransaction() { return new Object(); }
            @Override protected boolean isExistingTransaction(Object transaction) {
                return TransactionSynchronizationManager.isActualTransactionActive();
            }
            @Override protected void doBegin(Object transaction, org.springframework.transaction.TransactionDefinition definition) { }
            @Override protected Object doSuspend(Object transaction) { return transaction; }
            @Override protected void doResume(Object transaction, Object suspendedResources) { }
            @Override protected void doCommit(DefaultTransactionStatus status) { }
            @Override protected void doRollback(DefaultTransactionStatus status) { }
        };
        TransactionInterceptor interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(manager);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        ProxyFactory factory = new ProxyFactory(new SysOssConfigServiceImpl(mapper));
        factory.addAdvice(interceptor);
        ISysOssConfigService service = (ISysOssConfigService) factory.getProxy();

        new TransactionTemplate(manager, new DefaultTransactionDefinition()).executeWithoutResult(status -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            service.init();
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            String json = CacheUtils.get(CacheNames.SYS_OSS_CONFIG, "aliyun");
            assertNotNull(json, "OSS configuration must be visible before the upload commits");
            assertTrue(json.contains("test-bucket"));
            status.setRollbackOnly();
        });
        assertNotNull(CacheUtils.get(CacheNames.SYS_OSS_CONFIG, "aliyun"),
            "An upload rollback must not discard the global OSS initialization");
    }
}
