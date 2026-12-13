package org.dromara.common.tenant.handle;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.NullValue;
import net.sf.jsqlparser.expression.StringValue;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.common.tenant.properties.TenantProperties;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 自定义租户处理器
 *
 * @author Lion Li
 */
@Slf4j
public class PlusTenantLineHandler implements TenantLineHandler {

    private final TenantProperties tenantProperties;
    private final Set<String> excludedTables;

    public PlusTenantLineHandler(TenantProperties tenantProperties) {
        this.tenantProperties = tenantProperties;
        Set<String> tables = new HashSet<>();
        tables.add("gen_table");
        tables.add("gen_table_column");
        if (tenantProperties.getExcludes() != null) {
            for (String exclude : tenantProperties.getExcludes()) {
                tables.add(exclude.toLowerCase());
            }
        }
        this.excludedTables = Collections.unmodifiableSet(tables);
    }

    @Override
    public Expression getTenantId() {
        String tenantId = TenantHelper.getTenantId();
        if (StringUtils.isBlank(tenantId)) {
            log.error("无法获取有效的租户id -> Null");
            return new NullValue();
        }
        // 返回固定租户
        return new StringValue(tenantId);
    }

    @Override
    public boolean ignoreTable(String tableName) {
        String tenantId = TenantHelper.getTenantId();
        boolean excluded = excludedTables.contains(tableName.toLowerCase());
        // 判断是否有租户
        if (StringUtils.isNotBlank(tenantId)) {
            // 不需要过滤租户的表
            return excluded;
        }
        // 没有租户：平台级表照常放行
        if (excluded) {
            return true;
        }
        // 已登录却没有租户（访问员）还直接查租户级表：默认拒绝（06 方案第 3 节 G2）。
        // 以前这里返回 true，等于不加任何租户条件，会查出所有品牌的数据。
        // 访问员查交叉数据必须走 VisitorScope（内部用 TenantHelper.ignore 并强制带本人条件），那时不会进到这里。
        // 未登录的请求（登录、注册等匿名接口）和后台任务保持原行为
        if (LoginHelper.isLogin()) {
            log.error("已登录无租户的用户直接访问租户级表，已拒绝：table={}, loginId={}", tableName, LoginHelper.getUserIdStr());
            throw new ServiceException("当前账号不能访问该数据");
        }
        return true;
    }

}
