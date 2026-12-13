package org.dromara.common.tenant.resolver;

/**
 * 租户解析器
 * <p>
 * 由业务层实现，依据 tenantCode 查询实际租户 ID。
 *
 * @author SparkOne
 */
public interface TenantResolver {

    /**
     * 根据租户短代码解析租户 ID。
     *
     * @param code 租户短代码（子域名前缀）
     * @return 租户 ID，未知 code 时返回 null
     */
    String resolveTenantIdByCode(String code);
}
