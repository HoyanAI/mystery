package org.dromara.system.controller.system;

import cn.hutool.extra.spring.SpringUtil;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.domain.model.LoginUser;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.system.domain.SysMenu;
import org.dromara.system.domain.vo.RouterVo;
import org.dromara.system.domain.vo.SysUserVo;
import org.dromara.system.service.ISysMenuService;
import org.dromara.system.service.ISysUserService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.Mockito.*;

/** BUG-002：切换品牌只影响业务数据，本人资料和菜单仍属于登录租户。 */
@Tag("dev")
@Tag("prod")
class LoginTenantScopeTest {

    @ParameterizedTest
    @CsvSource({"000000,200001", "000000,300002", "200001,200001"})
    void readsProfileAndRoutesInLoginTenantThenRestoresBrand(String loginTenant, String brand) {
        LoginUser user = new LoginUser();
        user.setUserId(42L);
        user.setTenantId(loginTenant);
        user.setRolePermission(Set.of("employee"));
        user.setMenuPermission(Set.of("gs:store:list"));
        SysUserVo profile = new SysUserVo();
        profile.setTenantId(loginTenant);
        profile.setUserId(user.getUserId());
        ISysUserService users = mock(ISysUserService.class);
        ISysMenuService menus = mock(ISysMenuService.class);
        List<SysMenu> tree = List.of(new SysMenu());
        List<RouterVo> routes = List.of(new RouterVo());
        when(users.selectUserById(42L)).thenAnswer(i ->
            loginTenant.equals(TenantHelper.getTenantId()) ? profile : null);
        when(menus.selectMenuTreeByUserId(42L)).thenAnswer(i ->
            loginTenant.equals(TenantHelper.getTenantId()) ? tree : List.of());
        when(menus.buildMenus(tree)).thenReturn(routes);

        try (var spring = mockStatic(SpringUtil.class); var login = mockStatic(LoginHelper.class)) {
            spring.when(() -> SpringUtil.getProperty("tenant.enable")).thenReturn("true");
            login.when(LoginHelper::getLoginUser).thenReturn(user);
            login.when(LoginHelper::getTenantId).thenReturn(loginTenant);
            login.when(LoginHelper::getUserId).thenReturn(user.getUserId());
            TenantHelper.dynamic(brand, () -> {
                var info = new SysUserController(users, null, null, null, null).getInfo();
                assertThat(TenantHelper.getTenantId()).isEqualTo(brand);
                var routers = new SysMenuController(menus).getRouters();
                assertThat(TenantHelper.getTenantId()).isEqualTo(brand);
                assertAll(
                    () -> assertThat(info.getCode()).isEqualTo(R.SUCCESS),
                    () -> assertThat(routers.getData()).isEqualTo(routes));
                assertThat(info.getData().getUser()).isSameAs(profile);
                assertThat(info.getData().getRoles()).isEqualTo(user.getRolePermission());
                assertThat(info.getData().getPermissions()).isEqualTo(user.getMenuPermission());
            });
        }
    }
}
