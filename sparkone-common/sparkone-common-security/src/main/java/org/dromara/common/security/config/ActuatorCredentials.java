package org.dromara.common.security.config;

/**
 * actuator Basic 认证凭据。
 * <p>
 * 账号或密码任意一项未配置（null / 空白）时视为「未配置」，此时必须拒绝所有访问，
 * 而不是拿 "null:null" 之类的字符串去比对。
 *
 * @param username 账号
 * @param password 密码
 */
public record ActuatorCredentials(String username, String password) {

    /**
     * 账号和密码是否都已配置
     */
    public boolean isConfigured() {
        return username != null && !username.isBlank() && password != null && !password.isBlank();
    }

    /**
     * 供 SaHttpBasicUtil.check 使用的 "账号:密码" 字符串
     */
    public String basicAccount() {
        return username + ":" + password;
    }
}
