package org.dromara.common.tenant.filter;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 开发环境的租户兜底参数只从查询串取，不读请求体（避免 Tomcat 在过滤器里解析超限的 multipart）。
 */
@Tag("dev")
@Tag("prod")
class TenantResolveFilterQueryParamTest {

    @Test
    void readsParamFromQueryString() {
        assertEquals("qaiso", TenantResolveFilter.queryParam("a=1&tenant=qaiso&b=2", "tenant"));
        assertEquals("qa iso", TenantResolveFilter.queryParam("tenant=qa%20iso", "tenant"));
        assertEquals("", TenantResolveFilter.queryParam("tenant", "tenant"));
    }

    @Test
    void returnsNullWhenAbsent() {
        assertNull(TenantResolveFilter.queryParam(null, "tenant"));
        assertNull(TenantResolveFilter.queryParam("", "tenant"));
        assertNull(TenantResolveFilter.queryParam("tenantx=1&xtenant=2", "tenant"));
    }

    @Test
    void malformedEncodingIsSkippedInsteadOfThrowing() {
        assertNull(TenantResolveFilter.queryParam("tenant=%", "tenant"));
        assertNull(TenantResolveFilter.queryParam("tenant=%zz", "tenant"));
        assertEquals("qaiso", TenantResolveFilter.queryParam("bad=%zz&tenant=qaiso", "tenant"));
    }
}
