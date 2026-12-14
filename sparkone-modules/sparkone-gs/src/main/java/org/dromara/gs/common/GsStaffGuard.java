package org.dromara.gs.common;

import org.dromara.common.core.constant.TenantConstants;
import org.dromara.common.core.enums.UserType;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;

/**
 * 内部员工检查。访问员、平台黑名单是平台级数据（表不带租户），只能由登录租户为默认租户的后台用户操作；
 * 品牌客户账号即使有权限码也不允许。这里看登录租户，不看员工动态切换后的租户。
 *
 * @author jin
 */
public final class GsStaffGuard {

    private GsStaffGuard() {
    }

    /** 要求当前登录用户是默认租户（000000）的后台用户，否则报错 */
    public static void requireInternalStaff() {
        UserType type;
        String loginTenant;
        try {
            type = LoginHelper.getUserType();
            loginTenant = LoginHelper.getTenantId();
        } catch (Exception e) {
            throw new ServiceException("仅内部员工可以操作");
        }
        if (type != UserType.SYS_USER || !TenantConstants.DEFAULT_TENANT_ID.equals(loginTenant)) {
            throw new ServiceException("仅内部员工可以操作");
        }
    }
}
