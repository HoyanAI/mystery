package org.dromara.web.config;

import org.dromara.common.core.constant.CacheNames;
import org.dromara.common.redis.utils.CacheUtils;
import org.dromara.system.domain.SysTenant;
import org.dromara.system.domain.bo.SysTenantBo;
import org.dromara.system.mapper.SysTenantMapper;
import org.dromara.system.service.impl.SysTenantServiceImpl;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Tag("dev")
@Tag("prod")
class TenantAvailabilityCacheTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "different-tenant")
    void statusChangeEvictsTheActualTenantEvenWithoutACorrectRequestTenantId(String requestTenantId) {
        var mapper = mock(SysTenantMapper.class);
        var service = mock(SysTenantServiceImpl.class, CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        var tenant = new SysTenant(); tenant.setTenantId("actual-tenant");
        when(mapper.selectById(42L)).thenReturn(tenant);
        when(mapper.updateById(any(SysTenant.class))).thenReturn(1);
        var request = new SysTenantBo(); request.setId(42L); request.setTenantId(requestTenantId); request.setStatus("1");
        try (var cache = mockStatic(CacheUtils.class)) {
            assertEquals(1, service.updateTenantStatus(request));
            cache.verify(() -> CacheUtils.evict(CacheNames.SYS_TENANT, "actual-tenant"));
            cache.verifyNoMoreInteractions();
        }
    }
}
