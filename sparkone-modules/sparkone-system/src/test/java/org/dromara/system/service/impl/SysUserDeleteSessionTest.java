package org.dromara.system.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.system.domain.SysUserPost;
import org.dromara.system.domain.SysUserRole;
import org.dromara.system.mapper.SysUserMapper;
import org.dromara.system.mapper.SysUserPostMapper;
import org.dromara.system.mapper.SysUserRoleMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@Tag("dev")
@Tag("prod")
class SysUserDeleteSessionTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysUserServiceImpl service = new SysUserServiceImpl(userMapper, null, null, null,
        mock(SysUserRoleMapper.class), mock(SysUserPostMapper.class));

    @BeforeAll
    static void initMybatisMappings() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysUserRole.class);
        TableInfoHelper.initTableInfo(assistant, SysUserPost.class);
    }

    @BeforeEach
    void beginSynchronization() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void clearSynchronization() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void revokesSessionsOnlyAfterSuccessfulCommit(boolean batch) {
        try (var currentUser = mockStatic(LoginHelper.class); var sessions = mockStatic(StpUtil.class)) {
            currentUser.when(LoginHelper::isSuperAdmin).thenReturn(true);
            when(userMapper.deleteById(42L)).thenReturn(1);
            when(userMapper.deleteByIds(List.of(42L, 43L))).thenReturn(2);

            assertThat(delete(batch)).isEqualTo(batch ? 2 : 1);
            sessions.verifyNoInteractions();

            TransactionSynchronizationUtils.triggerAfterCommit();

            sessions.verify(() -> StpUtil.logout("sys_user:42"));
            if (batch) {
                sessions.verify(() -> StpUtil.logout("sys_user:43"));
            }
            sessions.verifyNoMoreInteractions();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void leavesSessionsAloneWhenDeletionFails(boolean batch) {
        try (var currentUser = mockStatic(LoginHelper.class); var sessions = mockStatic(StpUtil.class)) {
            currentUser.when(LoginHelper::isSuperAdmin).thenReturn(true);
            assertThatThrownBy(() -> delete(batch)).isInstanceOf(ServiceException.class);
            assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
            sessions.verifyNoInteractions();
        }
    }

    private int delete(boolean batch) {
        return batch ? service.deleteUserByIds(new Long[]{42L, 43L}) : service.deleteUserById(42L);
    }
}
