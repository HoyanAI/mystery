package org.dromara.upstream;

import org.dromara.common.core.utils.ip.RegionUtils;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * D-15：ip2region 3.x 结果末尾的国家码要去掉，与旧登录日志格式一致。
 */
@Tag("dev")
@Tag("prod")
class RegionUtilsNormalizeTest {

    private static String normalize(String s) {
        return ReflectionTestUtils.invokeMethod(RegionUtils.class, "normalize", s);
    }

    @Test
    void stripsTrailingCountryCode() {
        assertEquals("中国|江苏省|南京市", normalize("中国|江苏省|南京市|CN"));
        assertEquals("United States|California|Google LLC", normalize("United States|California|Google LLC|US"));
    }

    @Test
    void keepsNonCountryCodeLastField() {
        assertEquals("中国|广东省|深圳市|电信", normalize("中国|广东省|深圳市|电信"));
        // 小写、三位、含数字都不是国家码
        assertEquals("a|b|cn", normalize("a|b|cn"));
        assertEquals("a|b|USA", normalize("a|b|USA"));
        assertEquals("a|b|C1", normalize("a|b|C1"));
    }

    @Test
    void dropsZeroFieldsThenCountryCode() {
        assertEquals("中国|北京市", normalize("中国|0|北京市|0|CN"));
        assertEquals("未知", normalize("0|0|0|0"));
    }

    @Test
    void singleFieldIsNeverDropped() {
        assertEquals("CN", normalize("CN"));
    }

    @Test
    void realLookupHasNoCountryCodeSuffix() {
        String r = RegionUtils.getRegion("114.114.114.114");
        org.junit.jupiter.api.Assertions.assertFalse(r.matches(".*\\|[A-Z]{2}$"), r);
    }
}
