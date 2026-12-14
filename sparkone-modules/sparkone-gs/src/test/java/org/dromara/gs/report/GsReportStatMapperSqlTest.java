package org.dromara.gs.report;

import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.StringValue;
import org.apache.ibatis.annotations.Select;
import org.dromara.gs.report.mapper.GsReportStatMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 汇总 SQL 要经过租户拦截器的 JSqlParser 改写：确认 distinct on、派生表连接、filter 聚合、jsonb 取值、类型转换都能解析，
 * 并且主表与子查询里的 gs_task、gs_report_version 都被加上了租户条件
 */
@Tag("dev")
@Tag("prod")
class GsReportStatMapperSqlTest {

    private static final TenantLineInnerInterceptor INTERCEPTOR = new TenantLineInnerInterceptor(new TenantLineHandler() {
        @Override
        public Expression getTenantId() {
            return new StringValue("000123");
        }

        @Override
        public String getTenantIdColumn() {
            return "tenant_id";
        }

        @Override
        public boolean ignoreTable(String tableName) {
            return false;
        }
    });

    /** 把 MyBatis 动态 SQL 还原成可解析的普通 SQL：去掉 script、if 标签，foreach 换成占位符，${} 换成给定表达式 */
    private static String plain(String annotationSql, String keyExpr, String labelExpr, String groupBy) {
        String s = annotationSql.replace("<script>", "").replace("</script>", "")
            .replaceAll("<foreach[^>]*>.*?</foreach>", "(?)")
            .replaceAll("<if[^>]*>", "").replace("</if>", "")
            .replaceAll("#\\{[^}]*}", "?")
            .replace("${keyExpr}", keyExpr).replace("${labelExpr}", labelExpr)
            .replace("${regionExpr}", "cast(null as varchar)").replace("${codeExpr}", "cast(null as varchar)")
            .replace("${groupBy}", groupBy);
        return s;
    }

    private static String sqlOf(String method) {
        Method m = Arrays.stream(GsReportStatMapper.class.getMethods()).filter(x -> x.getName().equals(method)).findFirst().orElseThrow();
        return m.getAnnotation(Select.class).value()[0];
    }

    @Test
    void summaryParsesAndGetsTenantConditions() {
        String sql = plain(sqlOf("summary"), "coalesce(t.region, '')", "coalesce(t.region, '')", "coalesce(t.region, '')");
        String out = assertDoesNotThrow(() -> INTERCEPTOR.parserSingle(sql, null));
        // 主表、派生表、嵌套子查询都被加上租户条件（显式条件之外再叠加）
        assertTrue(count(out, "tenant_id = '000123'") >= 3, out);
        assertTrue(out.toLowerCase().contains("distinct on"), out);
    }

    @Test
    void nationalSummaryWithoutGroupByParses() {
        String sql = plain(sqlOf("summary"), "'all'", "'全国'", "").replace(" group by ", " ");
        assertDoesNotThrow(() -> INTERCEPTOR.parserSingle(sql, null));
    }

    @Test
    void moduleAverageParses() {
        String sql = plain(sqlOf("moduleAverage"), "", "", "");
        String out = assertDoesNotThrow(() -> INTERCEPTOR.parserSingle(sql, null));
        assertTrue(count(out, "tenant_id = '000123'") >= 3, out);
        assertTrue(out.contains("->>"), out);
        assertEquals(1, count(out, "::numeric"), out);
    }

    private static int count(String s, String part) {
        int n = 0;
        for (int i = s.indexOf(part); i >= 0; i = s.indexOf(part, i + part.length())) {
            n++;
        }
        return n;
    }
}
