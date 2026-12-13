package org.dromara.common.tenant.helper;

import cn.hutool.extra.spring.SpringUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mockStatic;

/**
 * TenantHelper.dynamic 结束时恢复线程里原来的动态租户（06 方案 C2）。
 * 以前结束时清空，员工切换租户的请求里只要业务代码调用过一次 dynamic，之后的查询就回到登录租户。
 */
@Tag("dev")
@Tag("prod")
class TenantHelperDynamicTest {

    @SuppressWarnings("unchecked")
    private static ThreadLocal<String> local() {
        return (ThreadLocal<String>) ReflectionTestUtils.getField(TenantHelper.class, "TEMP_DYNAMIC_TENANT");
    }

    private static String current() {
        return local().get();
    }

    @AfterEach
    void clear() {
        TenantHelper.clearDynamicLocal();
    }

    @Test
    void restoresRequestLevelTenantAfterNestedDynamic() {
        try (MockedStatic<SpringUtil> spring = mockStatic(SpringUtil.class)) {
            // SpringUtils.getProperty 继承自 hutool 的 SpringUtil，只能对父类做静态模拟
            spring.when(() -> SpringUtil.getProperty("tenant.enable")).thenReturn("true");
            // 模拟过滤器为员工切换租户设置的请求级动态租户
            local().set("200001");

            String inside = TenantHelper.dynamic("300002", TenantHelperDynamicTest::current);
            assertEquals("300002", inside);
            assertEquals("200001", current());

            TenantHelper.dynamic("300002", () -> TenantHelper.dynamic("400003", () -> {
                assertEquals("400003", current());
            }));
            assertEquals("200001", current());
        }
    }

    @Test
    void clearsWhenThereWasNoPreviousTenantAndRestoresOnException() {
        try (MockedStatic<SpringUtil> spring = mockStatic(SpringUtil.class)) {
            // SpringUtils.getProperty 继承自 hutool 的 SpringUtil，只能对父类做静态模拟
            spring.when(() -> SpringUtil.getProperty("tenant.enable")).thenReturn("true");
            TenantHelper.dynamic("300002", () -> assertEquals("300002", current()));
            assertNull(current());

            local().set("200001");
            assertThrows(IllegalStateException.class, () -> TenantHelper.dynamic("300002", () -> {
                throw new IllegalStateException("boom");
            }));
            assertEquals("200001", current());
        }
    }

    @Test
    void tenantIdFormatRejectsSqlMetacharacters() {
        org.junit.jupiter.api.Assertions.assertTrue(TenantHelper.isValidTenantId("255200"));
        org.junit.jupiter.api.Assertions.assertTrue(TenantHelper.isValidTenantId("000000"));
        org.junit.jupiter.api.Assertions.assertFalse(TenantHelper.isValidTenantId("x' OR '1'='1"));
        org.junit.jupiter.api.Assertions.assertFalse(TenantHelper.isValidTenantId(""));
        org.junit.jupiter.api.Assertions.assertFalse(TenantHelper.isValidTenantId(null));
        org.junit.jupiter.api.Assertions.assertFalse(TenantHelper.isValidTenantId("123456789012345678901"));
    }

    @Test
    void pushAndRestoreKeepRequestLevelTenant() {
        local().set("200001");
        String previous = TenantHelper.pushDynamic("300002");
        assertEquals("300002", current());
        TenantHelper.restoreDynamic(previous);
        assertEquals("200001", current());
        TenantHelper.clearDynamicLocal();
        TenantHelper.restoreDynamic(TenantHelper.pushDynamic("300002"));
        assertNull(current());
    }
}
