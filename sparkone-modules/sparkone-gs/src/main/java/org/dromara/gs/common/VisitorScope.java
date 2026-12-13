package org.dromara.gs.common;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.dromara.common.core.enums.UserType;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;

import java.util.List;
import java.util.function.Supplier;

/**
 * 访问员端查询交叉数据的唯一入口（06 账号与租户方案第 3 节 G3）。
 * <p>
 * 访问员不属于任何租户，查邀请、任务、答卷等租户级的交叉数据时要跨租户，但只能查本人的。
 * 访问员接口里不要直接写 {@code TenantHelper.ignore}，优先用会自动加上本人条件的方法：
 * <pre>
 * List&lt;GsInvitation&gt; list = VisitorScope.listOwned(invitationMapper, new LambdaQueryWrapper&lt;&gt;(), GsInvitation::getVisitorId);
 * </pre>
 * 只有联表等无法用这些方法表达的查询才用 {@link #crossTenant}，并且必须自己带上本人条件，审查时重点看。
 * 直接查租户级表会被 PlusTenantLineHandler 拒绝（G2）。
 *
 * @author jin
 */
public final class VisitorScope {

    private VisitorScope() {
    }

    /**
     * 当前登录的访问员编号；当前用户不是访问员时报错
     */
    public static Long requireVisitorId() {
        if (!LoginHelper.isLogin() || LoginHelper.getUserType() != UserType.VISITOR) {
            throw new ServiceException("仅访问员可以使用该功能");
        }
        return LoginHelper.getUserId();
    }

    /**
     * 在条件上加“属于当前访问员”。访问员端的每个交叉数据查询都必须带上
     */
    public static <T> LambdaQueryWrapper<T> ownedBy(LambdaQueryWrapper<T> wrapper, SFunction<T, Long> visitorColumn) {
        return wrapper.eq(visitorColumn, requireVisitorId());
    }

    /**
     * 跨租户执行访问员本人的查询。调用方必须用 {@link #ownedBy} 加上本人条件
     */
    public static <T> T crossTenant(Supplier<T> query) {
        requireVisitorId();
        return TenantHelper.ignore(query);
    }

    /**
     * 跨租户查询当前访问员本人的多条记录，自动加上本人条件
     */
    public static <T> List<T> listOwned(BaseMapper<T> mapper, LambdaQueryWrapper<T> wrapper, SFunction<T, Long> visitorColumn) {
        LambdaQueryWrapper<T> owned = ownedBy(wrapper, visitorColumn);
        return TenantHelper.ignore(() -> mapper.selectList(owned));
    }

    /**
     * 跨租户查询当前访问员本人的一条记录，自动加上本人条件；不存在或不属于本人时返回 null
     */
    public static <T> T oneOwned(BaseMapper<T> mapper, LambdaQueryWrapper<T> wrapper, SFunction<T, Long> visitorColumn) {
        LambdaQueryWrapper<T> owned = ownedBy(wrapper, visitorColumn);
        return TenantHelper.ignore(() -> mapper.selectOne(owned));
    }
}
