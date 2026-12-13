package org.dromara.common.satoken.core.service;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 令牌会话里取不到登录信息时，只对后台用户按编号回查权限（06 方案 C6）。
 * 访问员等其他用户类型的编号和 sys_user 不是同一套，回查会拿到某个后台用户的权限。
 */
@Tag("dev")
@Tag("prod")
class SaPermissionImplFallbackTest {

    @Test
    void onlySysUserLoginIdsFallBackToUserPermissions() {
        assertTrue(SaPermissionImpl.isSysUserLoginId("sys_user:1"));
        assertFalse(SaPermissionImpl.isSysUserLoginId("app_user:1"));
        assertFalse(SaPermissionImpl.isSysUserLoginId("visitor:1"));
        assertFalse(SaPermissionImpl.isSysUserLoginId("sys_user1"));
        assertFalse(SaPermissionImpl.isSysUserLoginId(null));
    }
}
