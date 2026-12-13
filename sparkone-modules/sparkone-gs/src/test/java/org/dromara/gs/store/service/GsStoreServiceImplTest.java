package org.dromara.gs.store.service;

import org.dromara.gs.common.GsStoreScope;
import org.dromara.gs.customer.mapper.GsCustomerStoreMapper;
import org.dromara.gs.store.mapper.GsStoreMapper;
import org.dromara.gs.store.service.impl.GsStoreServiceImpl;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 客户门户门店：授权为空时直接返回空列表，不查库
 */
@Tag("dev")
@Tag("prod")
class GsStoreServiceImplTest {

    @Test
    @SuppressWarnings("unchecked")
    void portalStoresSkipsMapperWhenNoGrants() {
        GsStoreMapper storeMapper = mock(GsStoreMapper.class);
        GsStoreServiceImpl service = new GsStoreServiceImpl(storeMapper, mock(GsCustomerStoreMapper.class), mock(ObjectProvider.class));
        try (MockedStatic<GsStoreScope> scope = mockStatic(GsStoreScope.class)) {
            scope.when(GsStoreScope::currentStoreIds).thenReturn(Set.of());
            assertTrue(service.selectPortalStores().isEmpty());
        }
        verifyNoInteractions(storeMapper);
    }
}
