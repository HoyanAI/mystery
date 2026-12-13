package org.dromara.common.tenant.handle;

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
        // 判断是否有租户
        if (StringUtils.isNotBlank(tenantId)) {
            // 不需要过滤租户的表
            return excludedTables.contains(tableName.toLowerCase());
        }
        return true;
    }

}
