package org.dromara.gs.common;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.dromara.common.core.constant.TenantConstants;
import org.dromara.common.core.enums.UserType;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.SpringUtils;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.customer.domain.GsCustomerStore;
import org.dromara.gs.customer.mapper.GsCustomerStoreMapper;

import java.util.HashSet;
import java.util.Set;

/**
 * 门店范围：客户可见的查询都经它加条件（06 账号与租户方案 2.2）。
 * <ul>
 *     <li>员工（登录租户 000000，用户类型 sys_user）：返回 null，表示不限门店；</li>
 *     <li>客户（登录租户不是 000000）：返回授权门店编号集合，可能为空，为空时调用方应直接返回空结果、不查库；</li>
 *     <li>访问员或未登录：报错。</li>
 * </ul>
 *
 * @author jin
 */
public final class GsStoreScope {

    private GsStoreScope() {
    }

    /**
     * 当前登录人可见的门店编号集合；null 表示不限
     */
    public static Set<Long> currentStoreIds() {
        return currentStoreIds(null);
    }

    /**
     * 同 {@link #currentStoreIds()}，mapper 为空时从容器取。单独开放是为了不依赖容器做单元测试
     */
    static Set<Long> currentStoreIds(GsCustomerStoreMapper mapper) {
        if (!LoginHelper.isLogin() || LoginHelper.getUserType() != UserType.SYS_USER) {
            throw new ServiceException("仅后台账号可以使用该功能");
        }
        if (TenantConstants.DEFAULT_TENANT_ID.equals(LoginHelper.getTenantId())) {
            return null;
        }
        GsCustomerStoreMapper storeMapper = mapper != null ? mapper : SpringUtils.getBean(GsCustomerStoreMapper.class);
        // 登录租户就是客户所属租户，租户条件由框架自动加；这里只按本人查
        Set<Long> ids = new HashSet<>();
        for (GsCustomerStore row : storeMapper.selectList(new LambdaQueryWrapper<GsCustomerStore>()
            .select(GsCustomerStore::getStoreId)
            .eq(GsCustomerStore::getUserId, LoginHelper.getUserId()))) {
            ids.add(row.getStoreId());
        }
        return ids;
    }
}
