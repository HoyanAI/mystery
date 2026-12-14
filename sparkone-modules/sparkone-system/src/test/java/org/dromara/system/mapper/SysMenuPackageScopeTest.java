package org.dromara.system.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.StringValue;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** BUG-001：角色补菜单后，所有实际授权查询仍须受所属品牌套餐约束。真实库对照见 X-API-12。 */
@Tag("dev")
@Tag("prod")
class SysMenuPackageScopeTest {

    @ParameterizedTest
    @ValueSource(strings = {"selectMenuTreeByUserId", "selectMenuPermsByUserId",
        "selectMenuListByUserId", "selectMenuPermsByRoleId"})
    void limitsEffectiveMenusToRoleTenantPackage(String statement) throws IOException {
        Configuration config = new Configuration();
        String resource = "mapper/system/SysMenuMapper.xml";
        try (var input = Resources.getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, config, resource, config.getSqlFragments()).parse();
        }
        var params = Map.of("ew", new QueryWrapper<>().eq("r.role_id", 1L), "userId", 2L, "roleId", 1L);
        String sql = config.getMappedStatement(SysMenuMapper.class.getName() + "." + statement)
            .getBoundSql(params).getSql();

        // 和应用配置一致，这几张表里只有 sys_role 受租户拦截器过滤。
        var interceptor = new TenantLineInnerInterceptor(new TenantLineHandler() {
            @Override
            public Expression getTenantId() {
                return new StringValue("810101");
            }

            @Override
            public boolean ignoreTable(String tableName) {
                return !"sys_role".equals(tableName);
            }
        });
        String rewritten = interceptor.parserSingle(sql, null).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        assertThat(rewritten).contains("r.tenant_id = '810101'", "r.tenant_id = '000000' or exists",
            "t.tenant_id = r.tenant_id", "p.package_id = t.package_id",
            "array_position(string_to_array(replace(p.menu_ids, ' ', ''), ','), cast(m.menu_id as text)) is not null");
    }
}
