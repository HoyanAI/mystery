package org.dromara.gs.common;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.enums.UserType;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.customer.domain.GsCustomerStore;
import org.dromara.gs.customer.mapper.GsCustomerStoreMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 门店范围：员工不限，客户取授权集合，访问员和未登录报错
 */
@Tag("dev")
@Tag("prod")
class GsStoreScopeTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsCustomerStore.class);
    }

    private static GsCustomerStore grant(long storeId) {
        GsCustomerStore row = new GsCustomerStore();
        row.setStoreId(storeId);
        return row;
    }

    @Test
    void staffInDefaultTenantIsUnlimited() {
        GsCustomerStoreMapper mapper = mock(GsCustomerStoreMapper.class);
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::isLogin).thenReturn(true);
            login.when(LoginHelper::getUserType).thenReturn(UserType.SYS_USER);
            login.when(LoginHelper::getTenantId).thenReturn("000000");
            assertNull(GsStoreScope.currentStoreIds(mapper));
            verify(mapper, never()).selectList(any(Wrapper.class));
        }
    }

    @Test
    void customerGetsGrantedStores() {
        GsCustomerStoreMapper mapper = mock(GsCustomerStoreMapper.class);
        when(mapper.selectList(any(Wrapper.class))).thenReturn(List.of(grant(1L), grant(2L)));
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::isLogin).thenReturn(true);
            login.when(LoginHelper::getUserType).thenReturn(UserType.SYS_USER);
            login.when(LoginHelper::getTenantId).thenReturn("123456");
            login.when(LoginHelper::getUserId).thenReturn(9L);
            assertEquals(Set.of(1L, 2L), GsStoreScope.currentStoreIds(mapper));
        }
    }

    @Test
    void customerWithoutGrantsGetsEmptySet() {
        GsCustomerStoreMapper mapper = mock(GsCustomerStoreMapper.class);
        when(mapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::isLogin).thenReturn(true);
            login.when(LoginHelper::getUserType).thenReturn(UserType.SYS_USER);
            login.when(LoginHelper::getTenantId).thenReturn("123456");
            login.when(LoginHelper::getUserId).thenReturn(9L);
            Set<Long> ids = GsStoreScope.currentStoreIds(mapper);
            assertTrue(ids != null && ids.isEmpty());
        }
    }

    @Test
    void visitorAndAnonymousAreRejected() {
        GsCustomerStoreMapper mapper = mock(GsCustomerStoreMapper.class);
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::isLogin).thenReturn(true);
            login.when(LoginHelper::getUserType).thenReturn(UserType.VISITOR);
            login.when(LoginHelper::getTenantId).thenReturn("000000");
            assertThrows(ServiceException.class, () -> GsStoreScope.currentStoreIds(mapper));
            login.when(LoginHelper::isLogin).thenReturn(false);
            assertThrows(ServiceException.class, () -> GsStoreScope.currentStoreIds(mapper));
            verify(mapper, never()).selectList(any(Wrapper.class));
        }
    }

    @Test
    void staffWithDynamicBrandTenantIsStillUnlimited() {
        GsCustomerStoreMapper mapper = mock(GsCustomerStoreMapper.class);
        try (MockedStatic<LoginHelper> login = mockStatic(LoginHelper.class);
             MockedStatic<org.dromara.common.tenant.helper.TenantHelper> tenant =
                 mockStatic(org.dromara.common.tenant.helper.TenantHelper.class)) {
            login.when(LoginHelper::isLogin).thenReturn(true);
            login.when(LoginHelper::getUserType).thenReturn(UserType.SYS_USER);
            login.when(LoginHelper::getTenantId).thenReturn("000000");
            tenant.when(org.dromara.common.tenant.helper.TenantHelper::getTenantId).thenReturn("123456");
            assertNull(GsStoreScope.currentStoreIds(mapper));
            verify(mapper, never()).selectList(any(Wrapper.class));
        }
    }
}
