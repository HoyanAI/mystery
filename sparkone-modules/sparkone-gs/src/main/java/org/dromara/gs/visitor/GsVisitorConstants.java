package org.dromara.gs.visitor;

/**
 * 访问员相关常量
 *
 * @author jin
 */
public interface GsVisitorConstants {

    /** 访问员端接口的权限码，登录时固定授予访问员 */
    String SELF_PERMISSION = "gs:visitor:self";

    /** 访问员的角色标识 */
    String ROLE_KEY = "gs_visitor";

    /** 认证状态：已注册，尚未提交认证资料 */
    String AUTH_REGISTERED = "registered";

    /** 认证状态：已提交，待审核 */
    String AUTH_PENDING = "pending";

    /** 认证状态：已认证 */
    String AUTH_VERIFIED = "verified";

    /** 认证状态：已驳回，需补资料 */
    String AUTH_REJECTED = "rejected";

    /** 短信场景：登录 */
    String SMS_SCENE_LOGIN = "login";

    /** 短信场景：注册 */
    String SMS_SCENE_REGISTER = "register";
}
