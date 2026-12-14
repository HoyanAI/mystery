package org.dromara.gs.task.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.dromara.gs.round.mapper.GsRoundStoreMapper;
import org.dromara.gs.store.config.GsStoreConfig;
import org.dromara.gs.store.service.GsStoreUsageChecker;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 门店使用检查：正式实现的判断，以及 GsStoreServiceImpl 用的 ObjectProvider 取到的是它
 */
@Tag("dev")
@Tag("prod")
class GsStoreUsageCheckerImplTest {

    @org.junit.jupiter.api.BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, org.dromara.gs.task.domain.GsTask.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, org.dromara.gs.round.domain.GsRoundStore.class);
    }

    @Test
    void usedWhenInRoundListOrTask() {
        GsRoundStoreMapper rs = mock(GsRoundStoreMapper.class);
        GsTaskMapper tm = mock(GsTaskMapper.class);
        GsStoreUsageCheckerImpl checker = new GsStoreUsageCheckerImpl(rs, tm);
        assertFalse(checker.isUsed(List.of(1L)));
        assertFalse(checker.isUsed(List.of()));

        when(rs.exists(any(Wrapper.class))).thenReturn(true);
        assertTrue(checker.isUsed(List.of(1L)));

        when(rs.exists(any(Wrapper.class))).thenReturn(false);
        when(tm.exists(any(Wrapper.class))).thenReturn(true);
        assertTrue(checker.isUsed(List.of(1L)));
    }

    @Configuration
    @Import({GsStoreConfig.class, GsStoreUsageCheckerImpl.class})
    static class Wiring {
        @Bean
        GsRoundStoreMapper roundStoreMapper() {
            return mock(GsRoundStoreMapper.class);
        }

        @Bean
        GsTaskMapper taskMapper() {
            return mock(GsTaskMapper.class);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void storeServiceResolvesTheRealCheckerEvenWithDefaultPresent() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext(Wiring.class)) {
            // 与 GsStoreServiceImpl 相同的取法
            ObjectProvider<GsStoreUsageChecker> provider = ctx.getBeanProvider(GsStoreUsageChecker.class);
            GsStoreUsageChecker picked = provider.getIfUnique(() -> provider.orderedStream().findFirst().orElseThrow());
            assertInstanceOf(GsStoreUsageCheckerImpl.class, picked);
        }
    }
}
