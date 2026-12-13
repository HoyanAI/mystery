package org.dromara.gs.visitor.service;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * 访问员验证码的键与后台用户分开，且登录、注册两个场景互不通用（06 方案 C8）
 */
@Tag("dev")
@Tag("prod")
class GsVisitorSmsServiceKeyTest {

    @Test
    void keysAreScopedToVisitorAndScene() {
        assertEquals("global:captcha_codes:visitor:login:13900000001", GsVisitorSmsService.key("13900000001", "login"));
        assertNotEquals(GsVisitorSmsService.key("13900000001", "login"), GsVisitorSmsService.key("13900000001", "register"));
        // 后台用户的短信验证码键是 global:captcha_codes:手机号
        assertNotEquals("global:captcha_codes:13900000001", GsVisitorSmsService.key("13900000001", "login"));
    }
}
