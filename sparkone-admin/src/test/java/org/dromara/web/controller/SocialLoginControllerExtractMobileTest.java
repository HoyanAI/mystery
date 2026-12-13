package org.dromara.web.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.zhyd.oauth.model.AuthUser;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 手机号抽取：企微 user detail、飞书嵌套结构，及空值处理。
 */
@Tag("dev")
@Tag("prod")
class SocialLoginControllerExtractMobileTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static Map<String, Object> parse(String json) throws Exception {
        return MAPPER.readValue(json, new TypeReference<>() {});
    }

    @Test
    void wecomUserDetailMobile() throws Exception {
        // /cgi-bin/auth/getuserdetail 示例
        var raw = parse("{\"errcode\":0,\"errmsg\":\"ok\",\"userid\":\"lisi\",\"gender\":\"1\","
            + "\"avatar\":\"http://shp.qpic.cn/x/0\",\"qr_code\":\"https://open.work.weixin.qq.com/wwopen/userQRCode?vcode=x\","
            + "\"mobile\":\" 13800000000 \",\"email\":\"lisi@example.com\"}");
        assertEquals("13800000000", SocialLoginController.extractMobile(raw));
    }

    @Test
    void numericMobileIsStringified() throws Exception {
        assertEquals("13800000001", SocialLoginController.extractMobile(parse("{\"phone\":13800000001}")));
    }

    @Test
    void keyPriorityAndBlankSkipped() throws Exception {
        assertEquals("139", SocialLoginController.extractMobile(parse("{\"mobile\":\"  \",\"phone\":null,\"phoneNumber\":\"139\"}")));
    }

    @Test
    void feishuNestedUserInfo() throws Exception {
        var raw = parse("{\"user_info\":{\"name\":\"x\",\"mobile\":\"+8613900000000\"},\"other\":1}");
        assertEquals("+8613900000000", SocialLoginController.extractMobile(raw));
    }

    @Test
    void nestedNotAnObjectIgnored() throws Exception {
        assertNull(SocialLoginController.extractMobile(parse("{\"user_info\":\"str\"}")));
    }

    @Test
    void noMobileAndNullInputs() throws Exception {
        assertNull(SocialLoginController.extractMobile(parse("{\"userid\":\"zhangsan\"}")));
        assertNull(SocialLoginController.extractMobile((Map<String, ?>) null));
        assertNull(SocialLoginController.extractMobile((AuthUser) null));
        assertNull(SocialLoginController.extractMobile(AuthUser.builder().uuid("u").build()));
    }
}
