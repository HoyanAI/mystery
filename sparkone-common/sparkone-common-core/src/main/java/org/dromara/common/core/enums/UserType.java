package org.dromara.common.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.dromara.common.core.utils.StringUtils;

/**
 * 用户类型
 *
 * @author Lion Li
 */
@Getter
@AllArgsConstructor
public enum UserType {

    /**
     * 后台系统用户
     */
    SYS_USER("sys_user"),

    /**
     * 移动客户端用户
     */
    APP_USER("app_user"),

    /**
     * 神访访问员：平台级账号，不属于任何租户，接口只在 /gs/m/** 下（06 账号与租户方案 2.3）。
     * getUserType 按包含关系匹配，visitor 与其他取值互不包含
     */
    VISITOR("visitor");

    /**
     * 用户类型标识（用于 token、权限识别等）
     */
    private final String userType;

    public static UserType getUserType(String str) {
        for (UserType value : values()) {
            if (StringUtils.contains(str, value.getUserType())) {
                return value;
            }
        }
        throw new RuntimeException("'UserType' not found By " + str);
    }

    /**
     * 访问员的授权类型前缀：visitor_password、visitor_sms
     */
    public static final String VISITOR_GRANT_PREFIX = "visitor_";

    /**
     * 是否为访问员的授权类型
     */
    public static boolean isVisitorGrantType(String grantType) {
        return grantType != null && grantType.startsWith(VISITOR_GRANT_PREFIX);
    }
}
