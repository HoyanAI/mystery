package org.dromara.gs.common;

import org.dromara.common.core.constant.TenantConstants;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.tenant.helper.TenantHelper;

/**
 * 品牌租户检查。门店、客户账号都是租户级数据，员工必须先切换到品牌租户才能管理。
 *
 * @author jin
 */
public final class GsTenantGuard {

    private GsTenantGuard() {
    }

    /**
     * 要求当前生效租户是品牌租户（非空且不是默认租户 000000），否则报错
     *
     * @return 当前品牌租户编号
     */
    public static String requireBrandTenant() {
        String tenantId = TenantHelper.getTenantId();
        if (StringUtils.isBlank(tenantId) || TenantConstants.DEFAULT_TENANT_ID.equals(tenantId)) {
            throw new ServiceException("请先切换到品牌租户");
        }
        return tenantId;
    }
}
