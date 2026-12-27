package org.dromara.gs.exam;

import cn.dev33.satoken.stp.StpUtil;
import org.dromara.common.core.constant.TenantConstants;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.common.GsStaffGuard;
import org.dromara.gs.common.GsTenantGuard;

import java.util.function.Supplier;

/**
 * 试卷的两种归属，以及各自的权限码和租户边界。后台的考试接口都必须经过 {@link #run}。
 * <p>
 * 通识考试属于平台，数据存在默认租户 000000 下，与项目考试共用同一组表。员工可能正停留在某个品牌租户的视角，
 * 所以这里固定切到默认租户执行，并限制只有内部员工可用。
 *
 * @author jin
 */
public enum GsExamSpace {

    /** 平台通识考试 */
    GLOBAL("global", "gs:examGlobal:"),
    /** 项目考试 */
    PROJECT("project", "gs:exam:");

    public static final String LIST = "list";
    public static final String EDIT = "edit";
    public static final String PUBLISH = "publish";
    public static final String RESET = "reset";

    private final String code;
    private final String permPrefix;

    GsExamSpace(String code, String permPrefix) {
        this.code = code;
        this.permPrefix = permPrefix;
    }

    public String code() {
        return code;
    }

    /** 按路径里的归属取值，取不到报错 */
    public static GsExamSpace of(String code) {
        for (GsExamSpace s : values()) {
            if (s.code.equals(code)) {
                return s;
            }
        }
        throw new ServiceException("考试归属不正确");
    }

    /**
     * 校验该归属的权限码与租户身份，再在对应租户里执行。
     * 接口注解只能写“两种权限任一”，真正区分通识与项目的检查在这里
     */
    public <T> T run(String action, Supplier<T> body) {
        StpUtil.checkPermission(permPrefix + action);
        if (this == GLOBAL) {
            GsStaffGuard.requireInternalStaff();
            return TenantHelper.dynamic(TenantConstants.DEFAULT_TENANT_ID, body);
        }
        GsTenantGuard.requireBrandTenant();
        return body.get();
    }
}
