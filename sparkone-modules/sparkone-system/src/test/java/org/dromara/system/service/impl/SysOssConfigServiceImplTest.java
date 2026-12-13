package org.dromara.system.service.impl;

import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.system.mapper.SysOssConfigMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.function.Supplier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

@Tag("local")
@Tag("dev")
@Tag("test")
@Tag("prod")
@ExtendWith(MockitoExtension.class)
class SysOssConfigServiceImplTest {

    @Mock
    private SysOssConfigMapper baseMapper;

    @InjectMocks
    private SysOssConfigServiceImpl service;

    @Test
    void initLoadsGlobalConfigsWithoutTenantFiltering() {
        try (MockedStatic<TenantHelper> tenantHelper = mockStatic(TenantHelper.class)) {
            tenantHelper.when(() -> TenantHelper.ignore(any(Supplier.class)))
                .thenAnswer(invocation -> invocation.getArgument(0, Supplier.class).get());

            service.init();

            tenantHelper.verify(() -> TenantHelper.ignore(any(Supplier.class)));
            verify(baseMapper).selectList();
        }
    }
}
