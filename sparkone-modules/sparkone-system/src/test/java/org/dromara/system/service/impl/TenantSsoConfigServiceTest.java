package org.dromara.system.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.system.domain.SysTenantSsoConfig;
import org.dromara.system.domain.bo.SysTenantSsoConfigBo;
import org.dromara.system.domain.vo.SysTenantVo;
import org.dromara.system.mapper.SysTenantSsoConfigMapper;
import org.dromara.system.service.ISysTenantService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.MockedStatic;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.function.Supplier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TenantSsoConfigServiceImpl} 纯 Mockito 单元测试。
 *
 * @author SparkOne
 */
@Tag("dev")
@DisplayName("租户 SSO 配置服务单元测试")
@ExtendWith(MockitoExtension.class)
class TenantSsoConfigServiceTest {

    @Mock
    private SysTenantSsoConfigMapper baseMapper;

    @Mock
    private ISysTenantService tenantService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TenantSsoConfigServiceImpl service;

    /**
     * MyBatis-Plus LambdaWrapper 依赖实体的 TableInfo/ColumnCache；
     * 纯 Mockito 环境下需提前初始化，否则调用 .set(SFunction, v) 会抛
     * "can not find lambda cache for this entity"。
     */
    @BeforeAll
    static void initMybatisLambdaCache() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, SysTenantSsoConfig.class);
    }

    @DisplayName("saveOrUpdate - isDeptMaster=true 时重置同租户其他行")
    @Test
    void saveOrUpdate_whenIsDeptMasterTrue_resetsOthers() {
        SysTenantSsoConfigBo bo = new SysTenantSsoConfigBo();
        bo.setTenantId("000000");
        bo.setPlatform("dingtalk");
        bo.setIsDeptMaster(true);

        SysTenantVo tenantVo = new SysTenantVo();
        tenantVo.setTenantId("000000");
        tenantVo.setTenantCode("root");
        when(tenantService.queryByTenantId("000000")).thenReturn(tenantVo);

        try (MockedStatic<TenantHelper> helper = Mockito.mockStatic(TenantHelper.class);
             MockedStatic<LoginHelper> login = Mockito.mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::getTenantId).thenReturn("000000");
            helper.when(() -> TenantHelper.ignore(any(Runnable.class)))
                .thenAnswer(inv -> {
                    inv.getArgument(0, Runnable.class).run();
                    return null;
                });
            helper.when(() -> TenantHelper.ignore(any(Supplier.class)))
                .thenAnswer(inv -> inv.getArgument(0, Supplier.class).get());
            helper.when(() -> TenantHelper.dynamic(eq("000000"), any(Runnable.class)))
                .thenAnswer(inv -> {
                    inv.getArgument(1, Runnable.class).run();
                    return null;
                });
            helper.when(() -> TenantHelper.dynamic(eq("000000"), any(Supplier.class)))
                .thenAnswer(inv -> inv.getArgument(1, Supplier.class).get());

            service.saveOrUpdate(bo);
        }

        // 捕获 update(null, LambdaUpdate) 调用：证明互斥重置逻辑执行
        ArgumentCaptor<Wrapper> wrapperCap = ArgumentCaptor.forClass(Wrapper.class);
        verify(baseMapper).update(isNull(), wrapperCap.capture());
        // 至少应当构造了一个 LambdaUpdateWrapper
        Wrapper captured = wrapperCap.getValue();
        org.assertj.core.api.Assertions.assertThat(captured).isInstanceOf(LambdaUpdateWrapper.class);

        // 新增路径：应调用 insert
        verify(baseMapper).insert(any(SysTenantSsoConfig.class));
    }

    @DisplayName("saveOrUpdate - isDeptMaster=false 时不执行互斥重置")
    @Test
    void saveOrUpdate_whenIsDeptMasterFalse_skipsReset() {
        SysTenantSsoConfigBo bo = new SysTenantSsoConfigBo();
        bo.setTenantId("000000");
        bo.setPlatform("dingtalk");
        bo.setIsDeptMaster(false);

        SysTenantVo tenantVo = new SysTenantVo();
        tenantVo.setTenantId("000000");
        tenantVo.setTenantCode("root");
        when(tenantService.queryByTenantId("000000")).thenReturn(tenantVo);

        try (MockedStatic<TenantHelper> helper = Mockito.mockStatic(TenantHelper.class);
             MockedStatic<LoginHelper> login = Mockito.mockStatic(LoginHelper.class)) {
            login.when(LoginHelper::getTenantId).thenReturn("000000");
            helper.when(() -> TenantHelper.ignore(any(Runnable.class)))
                .thenAnswer(inv -> {
                    inv.getArgument(0, Runnable.class).run();
                    return null;
                });
            helper.when(() -> TenantHelper.ignore(any(Supplier.class)))
                .thenAnswer(inv -> inv.getArgument(0, Supplier.class).get());
            helper.when(() -> TenantHelper.dynamic(eq("000000"), any(Runnable.class)))
                .thenAnswer(inv -> {
                    inv.getArgument(1, Runnable.class).run();
                    return null;
                });
            helper.when(() -> TenantHelper.dynamic(eq("000000"), any(Supplier.class)))
                .thenAnswer(inv -> inv.getArgument(1, Supplier.class).get());

            service.saveOrUpdate(bo);
        }

        // 未触发互斥重置：不应调用 update(null, LambdaUpdate)
        verify(baseMapper, never()).update(isNull(), any(Wrapper.class));
        // 新增路径：仍调用 insert
        verify(baseMapper).insert(any(SysTenantSsoConfig.class));
    }
}
