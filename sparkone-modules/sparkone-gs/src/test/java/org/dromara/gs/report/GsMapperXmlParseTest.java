package org.dromara.gs.report;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.mapping.BoundSql;
import org.dromara.gs.report.mapper.GsReportStatMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.RegexPatternTypeFilter;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 不连库：让 org.dromara.gs 下所有 Mapper 接口走一遍 MyBatis 注册，注解里的 {@code <script>} 会真正做 XML 解析，
 * 坏 XML（例如裸的 {@code <>}）在这里直接失败，而不是等到应用启动
 */
@Tag("dev")
@Tag("prod")
class GsMapperXmlParseTest {

    private static final MybatisConfiguration CONFIG = new MybatisConfiguration();

    @BeforeAll
    static void registerAll() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(org.springframework.beans.factory.annotation.AnnotatedBeanDefinition d) {
                return d.getMetadata().isInterface();
            }
        };
        scanner.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*Mapper")));
        for (BeanDefinition bd : scanner.findCandidateComponents("org.dromara.gs")) {
            Class<?> mapper = Class.forName(bd.getBeanClassName());
            assertDoesNotThrow(() -> CONFIG.addMapper(mapper), "Mapper 注册失败：" + mapper.getName());
        }
        // 触发延迟解析的语句（注解 SQL 在这里才真正构建）
        assertDoesNotThrow(CONFIG::getMappedStatementNames);
    }

    @Test
    void allGsMappersRegistered() {
        assertTrue(CONFIG.getMappedStatementNames().stream().anyMatch(n -> n.endsWith("GsReportStatMapper.summary")));
        assertTrue(CONFIG.getMappedStatementNames().stream().anyMatch(n -> n.endsWith("GsTaskMapper.selectById")));
    }

    private static BoundSql bound(String method, Map<String, Object> params) {
        return CONFIG.getMappedStatement(GsReportStatMapper.class.getName() + "." + method).getBoundSql(params);
    }

    private static Map<String, Object> params(Object storeIds) {
        Map<String, Object> p = new HashMap<>();
        p.put("tenantId", "000123");
        p.put("roundId", 1L);
        p.put("passLine", new BigDecimal("80"));
        p.put("storeIds", storeIds);
        p.put("keyExpr", "coalesce(t.region, '')");
        p.put("labelExpr", "coalesce(t.region, '')");
        p.put("regionExpr", "cast(null as varchar)");
        p.put("codeExpr", "cast(null as varchar)");
        p.put("groupBy", "coalesce(t.region, '')");
        p.put("moduleKey", "m_1");
        return p;
    }

    @Test
    void summaryWithNullAndWithStoreIds() {
        String none = bound("summary", params(null)).getSql();
        assertFalse(none.contains("t.store_id in"), none);
        assertTrue(none.contains("group by"), none);
        BoundSql with = bound("summary", params(List.of(1L, 2L, 3L)));
        assertTrue(with.getSql().contains("t.store_id in (?,?,?)") || with.getSql().replaceAll("\\s+", "").contains("t.store_idin(?,?,?)"),
            with.getSql());
        assertTrue(with.getSql().contains("t.status != 'cancelled'"), with.getSql());
        // 不带分组的全国汇总
        Map<String, Object> national = params(null);
        national.put("groupBy", null);
        assertFalse(bound("summary", national).getSql().contains("group by"));
    }

    @Test
    void moduleAverageWithNullAndWithStoreIds() {
        assertFalse(bound("moduleAverage", params(null)).getSql().contains("t.store_id in"));
        assertTrue(bound("moduleAverage", params(List.of(7L))).getSql().replaceAll("\\s+", "").contains("t.store_idin(?)"));
    }
}
