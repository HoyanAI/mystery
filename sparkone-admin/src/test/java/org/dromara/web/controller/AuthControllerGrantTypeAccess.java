package org.dromara.web.controller;

/**
 * 测试辅助：访问 AuthController 的包级方法
 */
public final class AuthControllerGrantTypeAccess {

    private AuthControllerGrantTypeAccess() {
    }

    public static boolean has(String configured, String grantType) {
        return AuthController.hasGrantType(configured, grantType);
    }
}
