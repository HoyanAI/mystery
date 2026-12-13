package org.dromara.web.service;

import me.zhyd.oauth.model.AuthUser;
import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 企业微信接口响应解析（载荷取自企微公开 API 文档的示例结构）。
 */
@Tag("dev")
@Tag("prod")
class WeComOAuthServiceParseTest {

    @Test
    void accessTokenSuccess() {
        String resp = "{\"errcode\":0,\"errmsg\":\"ok\",\"access_token\":\"accesstoken000001\",\"expires_in\":7200}";
        assertEquals("accesstoken000001", WeComOAuthService.parseAccessToken(resp));
    }

    @Test
    void accessTokenErrorCode() {
        String resp = "{\"errcode\":40013,\"errmsg\":\"invalid corpid, hint: [1700000000_1_abc], from ip: 1.2.3.4\"}";
        ServiceException e = assertThrows(ServiceException.class, () -> WeComOAuthService.parseAccessToken(resp));
        assertTrue(e.getMessage().contains("invalid corpid"));
    }

    @Test
    void accessTokenMissingErrcodeIsTreatedAsFailure() {
        assertThrows(ServiceException.class, () -> WeComOAuthService.parseAccessToken("{\"access_token\":\"x\"}"));
    }

    @Test
    void accessTokenOkButNoTokenReturnsNull() {
        assertNull(WeComOAuthService.parseAccessToken("{\"errcode\":0,\"errmsg\":\"ok\"}"));
    }

    @Test
    void getUserInfoMember() {
        String resp = "{\"errcode\":0,\"errmsg\":\"ok\",\"userid\":\"zhangsan\",\"user_ticket\":\"USER_TICKET\"}";
        AuthUser u = WeComOAuthService.parseUserInfo(resp);
        assertEquals("zhangsan", u.getUuid());
        assertEquals("zhangsan", u.getUsername());
        assertEquals("wecom", u.getSource());
        assertNull(u.getRawUserInfo());
    }

    @Test
    void getUserInfoNonMemberOnlyOpenid() {
        String resp = "{\"errcode\":0,\"errmsg\":\"ok\",\"openid\":\"OPENID\",\"external_userid\":\"EXTERNAL\"}";
        ServiceException e = assertThrows(ServiceException.class, () -> WeComOAuthService.parseUserInfo(resp));
        assertTrue(e.getMessage().contains("非企业成员"));
    }

    @Test
    void getUserInfoBlankUserid() {
        assertThrows(ServiceException.class,
            () -> WeComOAuthService.parseUserInfo("{\"errcode\":0,\"errmsg\":\"ok\",\"userid\":\"\"}"));
    }

    @Test
    void getUserInfoErrorCode() {
        String resp = "{\"errcode\":40029,\"errmsg\":\"invalid code\"}";
        ServiceException e = assertThrows(ServiceException.class, () -> WeComOAuthService.parseUserInfo(resp));
        assertTrue(e.getMessage().contains("invalid code"));
    }

    @Test
    void getUserInfoErrcodeAsStringStillNumeric() {
        // Hutool 对字符串形式的数字同样转换；保持原行为
        AuthUser u = WeComOAuthService.parseUserInfo("{\"errcode\":\"0\",\"userid\":\"lisi\"}");
        assertEquals("lisi", u.getUuid());
    }
}
