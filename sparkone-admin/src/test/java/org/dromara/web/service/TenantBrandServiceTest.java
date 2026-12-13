package org.dromara.web.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.system.domain.SysTenant;
import org.dromara.system.mapper.SysTenantMapper;
import org.dromara.system.service.ITenantSsoConfigService;
import org.dromara.web.domain.vo.TenantBrandVo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.MockedStatic;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link TenantBrandService} 纯 Mockito 单元测试。
 *
 * @author SparkOne
 */
@Tag("dev")
@DisplayName("租户品牌服务单元测试")
@ExtendWith(MockitoExtension.class)
class TenantBrandServiceTest {

    @Mock
    private SysTenantMapper sysTenantMapper;

    @Mock
    private ITenantSsoConfigService tenantSsoConfigService;

    @InjectMocks
    private TenantBrandService tenantBrandService;

    @DisplayName("getByCode - 命中租户时返回包含已启用 SSO 平台的 VO")
    @Test
    void getByCode_whenFound_returnsVoWithEnabledPlatforms() {
        SysTenant tenant = new SysTenant();
        tenant.setTenantId("000000");
        tenant.setTenantCode("root");
        tenant.setBrandName("Spark One");
        tenant.setLogoUrl("https://cdn/logo.png");
        tenant.setLoginMode("BOTH");

        when(sysTenantMapper.selectOne(any(Wrapper.class))).thenReturn(tenant);
        when(tenantSsoConfigService.enabledLoginPlatforms(eq("000000")))
            .thenReturn(List.of("dingtalk", "wecom"));

        try (MockedStatic<TenantHelper> helper = Mockito.mockStatic(TenantHelper.class)) {
            helper.when(() -> TenantHelper.ignore(any(Supplier.class)))
                .thenAnswer(inv -> inv.getArgument(0, Supplier.class).get());

            TenantBrandVo vo = tenantBrandService.getByCode("root");

            assertThat(vo).isNotNull();
            assertThat(vo.getTenantId()).isEqualTo("000000");
            assertThat(vo.getTenantCode()).isEqualTo("root");
            assertThat(vo.getBrandName()).isEqualTo("Spark One");
            assertThat(vo.getLogoUrl()).isEqualTo("https://cdn/logo.png");
            assertThat(vo.getLoginMode()).isEqualTo("BOTH");
            assertThat(vo.getSsoPlatforms()).containsExactly("dingtalk", "wecom");
        }
    }

    @DisplayName("getByCode - 查不到租户时返回 null")
    @Test
    void getByCode_whenNotFound_returnsNull() {
        when(sysTenantMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        try (MockedStatic<TenantHelper> helper = Mockito.mockStatic(TenantHelper.class)) {
            helper.when(() -> TenantHelper.ignore(any(Supplier.class)))
                .thenAnswer(inv -> inv.getArgument(0, Supplier.class).get());

            TenantBrandVo vo = tenantBrandService.getByCode("unknown");

            assertThat(vo).isNull();
        }
    }
}
