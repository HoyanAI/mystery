package org.dromara.upstream;

import org.dromara.common.core.constant.CacheNames;
import org.dromara.common.core.utils.SpringUtils;
import org.dromara.common.oss.core.OssClient;
import org.dromara.common.oss.factory.OssFactory;
import org.dromara.common.redis.utils.CacheUtils;
import org.dromara.system.domain.SysOss;
import org.dromara.system.mapper.SysOssMapper;
import org.dromara.system.service.impl.SysOssServiceImpl;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.support.GenericApplicationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.anyCollection;

@Tag("dev")
@Tag("prod")
class OssDeletionCacheTest {
    @BeforeAll static void cacheContext() {
        var ctx = new GenericApplicationContext();
        ctx.getBeanFactory().registerSingleton("cacheManager", new ConcurrentMapCacheManager());
        ctx.refresh();
        var holder = new SpringUtils();
        holder.setApplicationContext(ctx);
        holder.postProcessBeanFactory(ctx.getBeanFactory());
    }

    @Test void deletionEvictsOnlyDeletedFilesAfterStorageAndDatabaseSucceed() {
        var mapper = mock(SysOssMapper.class);
        var storage = mock(OssClient.class);
        var file = new SysOss();
        file.setOssId(42L);file.setService("qa");file.setUrl("https://qa.invalid/file");
        when(mapper.selectByIds(anyCollection())).thenReturn(List.of(file));
        when(mapper.deleteByIds(anyCollection())).thenReturn(1);
        CacheUtils.put(CacheNames.SYS_OSS,42L,"deleted");
        CacheUtils.put(CacheNames.SYS_OSS,43L,"retained");
        try (var factory = mockStatic(OssFactory.class)) {
            factory.when(()->OssFactory.instance("qa")).thenReturn(storage);
            assertTrue(new SysOssServiceImpl(mapper).deleteWithValidByIds(List.of(42L),true));
            assertNull(CacheUtils.get(CacheNames.SYS_OSS,42L));
            assertEquals("retained",CacheUtils.get(CacheNames.SYS_OSS,43L));
            verify(storage).delete(file.getUrl());
        }
    }
}
