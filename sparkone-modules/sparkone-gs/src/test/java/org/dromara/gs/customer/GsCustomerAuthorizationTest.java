package org.dromara.gs.customer;

import cn.dev33.satoken.annotation.SaCheckPermission;
import org.dromara.gs.customer.controller.GsCustomerController;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

@Tag("dev")
@Tag("prod")
class GsCustomerAuthorizationTest {

    @Test
    void authorizationCanReadExistingStoreIdsWithoutCustomerDetails() {
        assertPermission("/{userId}/storeIds", "gs:customer:auth");
        assertPermission("/{userId}", "gs:customer:query");
    }

    @Test
    void authorizationCanSearchStoresWithoutStoreListPermission() {
        assertPermission("/storeOptions", "gs:customer:auth");
    }

    private static void assertPermission(String path, String permission) {
        var endpoint = Arrays.stream(GsCustomerController.class.getDeclaredMethods())
            .filter(m -> m.isAnnotationPresent(GetMapping.class))
            .filter(m -> Arrays.asList(m.getAnnotation(GetMapping.class).value()).contains(path))
            .findFirst().orElseThrow(() -> new AssertionError("缺少 GET /gs/customer" + path));
        assertArrayEquals(new String[]{permission}, endpoint.getAnnotation(SaCheckPermission.class).value());
    }
}
