package org.dromara.gs.customer;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.customer.domain.GsCustomerStore;
import org.dromara.gs.customer.domain.vo.GsCustomerStoreOptionVo;
import org.dromara.gs.customer.mapper.GsCustomerStoreMapper;
import org.dromara.gs.customer.service.impl.GsCustomerServiceImpl;
import org.dromara.gs.store.domain.GsStore;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.dromara.gs.store.mapper.GsStoreMapper;
import org.dromara.system.domain.SysRole;
import org.dromara.system.domain.SysUser;
import org.dromara.system.mapper.SysRoleMapper;
import org.dromara.system.mapper.SysUserMapper;
import org.dromara.system.mapper.SysUserRoleMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Tag("dev")
@Tag("prod")
@ExtendWith(MockitoExtension.class)
class GsCustomerStoreOptionsTest {

    @Mock private SysUserMapper userMapper;
    @Mock private SysRoleMapper roleMapper;
    @Mock private SysUserRoleMapper userRoleMapper;
    @Mock private GsCustomerStoreMapper customerStoreMapper;
    @Mock private GsStoreMapper storeMapper;
    @InjectMocks private GsCustomerServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> type : List.of(SysRole.class, GsStore.class, GsCustomerStore.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), type);
        }
    }

    @Test
    void bothReadsRequireABrand() {
        try (var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("000000");
            assertThrows(ServiceException.class, () -> service.selectStoreIds(7L));
            assertThrows(ServiceException.class, () -> service.selectStoreOptions(new GsStoreBo(), new PageQuery(10, 1)));
            verifyNoInteractions(userMapper, roleMapper, customerStoreMapper, storeMapper);
        }
    }

    @Test
    void onlyACustomerInTheCurrentBrandCanBePreselected() {
        try (var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            SysRole role = new SysRole();
            role.setRoleId(3L);
            when(roleMapper.selectList(any())).thenReturn(List.of(role));
            assertThrows(ServiceException.class, () -> service.selectStoreIds(8L));
            when(userMapper.selectById(7L)).thenReturn(new SysUser());
            assertThrows(ServiceException.class, () -> service.selectStoreIds(7L));
            verifyNoInteractions(customerStoreMapper);

            when(userRoleMapper.exists(any())).thenReturn(true);
            GsCustomerStore grant = new GsCustomerStore();
            grant.setStoreId(11L);
            when(customerStoreMapper.selectList(any())).thenReturn(List.of(grant));
            assertEquals(List.of(11L), service.selectStoreIds(7L));
            // 原授权不因门店暂时停用而丢失
            verifyNoInteractions(storeMapper);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void optionsForceEnabledStoresAndOnlySelectDisplayColumns() {
        try (var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            GsStoreBo query = new GsStoreBo();
            query.setStatus("1");
            query.setCity("杭州");
            query.setStoreCode("S1");
            query.setStoreName("西湖");
            Page<GsCustomerStoreOptionVo> page = new Page<>(1, 10, 23);
            when(storeMapper.selectVoPage(any(), any(), eq(GsCustomerStoreOptionVo.class))).thenReturn(page);
            assertEquals(23L, service.selectStoreOptions(query, new PageQuery(10, 1)).getTotal());

            ArgumentCaptor<LambdaQueryWrapper<GsStore>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
            verify(storeMapper).selectVoPage(any(), captor.capture(), eq(GsCustomerStoreOptionVo.class));
            LambdaQueryWrapper<GsStore> wrapper = captor.getValue();
            assertEquals("store_id,store_code,store_name,city,region,sub_region", wrapper.getSqlSelect());
            String sql = wrapper.getSqlSegment();
            assertTrue(sql.contains("status =") && sql.contains("city ="));
            assertTrue(sql.contains("store_code LIKE") && sql.contains("store_name LIKE"));
            assertTrue(sql.contains("ORDER BY create_time DESC") && sql.contains("store_id ASC"));
            assertTrue(wrapper.getParamNameValuePairs().values().containsAll(List.of("0", "杭州", "%S1%", "%西湖%")));
        }
    }
}
