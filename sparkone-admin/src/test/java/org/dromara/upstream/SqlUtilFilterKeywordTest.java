package org.dromara.upstream;

import cn.hutool.core.exceptions.UtilException;
import org.dromara.common.core.utils.sql.SqlUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * S-01 / D-13：SQL 关键字过滤。修正上游两个缺陷：先删空白导致带空格关键字失效、匹配变成区分大小写。
 */
@Tag("dev")
@Tag("prod")
class SqlUtilFilterKeywordTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"100", "0,100,101", "ancestors", "create_time desc", "user_name asc", "sort_order", "creator asc",
        "dept_id", "sys_dept.ancestors", "createTime"})
    void normalValuesPass(String value) {
        assertDoesNotThrow(() -> SqlUtil.filterKeyword(value));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        // 小写 / 大写 / 混合大小写
        "1 and 1=1", "1 AND 1=1", "1 AnD 1=1",
        "1 union select 1", "1 UNION SELECT 1", "1 UnIoN sElEcT 1",
        "sleep(5)", "SLEEP(5)", "SlEeP(5)",
        "updatexml(1,1,1)", "UPDATEXML(1,1,1)", "extractvalue(1,1)", "EXTRACTVALUE(1,1)",
        "1 or 1=1", "1 OR 1=1", "1 Or 1=1",
        "x; drop table sys_user", "x; DROP TABLE sys_user",
        "select * from t", "SELECT * FROM t", "delete from t", "insert into t", "update t set a=1",
        "exec xp_cmdshell", "EXEC xp_cmdshell",
        "information_schema.tables", "INFORMATION_SCHEMA.TABLES",
        "user()", "1/**/or/**/1", "1+1",
        // 空白变形：制表符、换行、多空格、全角空格
        "1 and\t1=1", "1 AND\n1=1", "1   and    1=1", "1　and　1=1", "select\t*", "SELECT\r\n*",
        // 编码换行与 VT
        "1%0A", "1%0a", "a\u000Bb"
    })
    void injectionPayloadsAreRejected(String value) {
        assertThrows(UtilException.class, () -> SqlUtil.filterKeyword(value), value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"'", "1'", "a' or '1'='1", "' OR 1=1 --", "x'y"})
    void singleQuoteIsRejected(String value) {
        assertThrows(UtilException.class, () -> SqlUtil.filterKeyword(value), value);
    }

    @Test
    void keywordsWithTrailingSpaceAreNotDefeatedByWhitespaceStripping() {
        // 上游缺陷 (a)：先剥掉全部空白，"and " 永远匹配不到
        assertThrows(UtilException.class, () -> SqlUtil.filterKeyword("1 and 2"));
        assertThrows(UtilException.class, () -> SqlUtil.filterKeyword("a select b"));
    }

    @Test
    void matchIsCaseInsensitive() {
        // 上游缺陷 (b)：匹配变成区分大小写，SLEEP( 能绕过
        assertThrows(UtilException.class, () -> SqlUtil.filterKeyword("SLEEP(1)"));
        assertThrows(UtilException.class, () -> SqlUtil.filterKeyword("UpdateXml(1,1,1)"));
    }

    @Test
    void wordBoundaryAvoidsFalsePositives() {
        assertDoesNotThrow(() -> SqlUtil.filterKeyword("creator asc"));
        assertDoesNotThrow(() -> SqlUtil.filterKeyword("android_id desc"));
        assertDoesNotThrow(() -> SqlUtil.filterKeyword("mayor desc"));
    }

    @Test
    void orderByWhitelistStillWorks() {
        assertDoesNotThrow(() -> SqlUtil.escapeOrderBySql("create_time desc"));
        assertDoesNotThrow(() -> SqlUtil.escapeOrderBySql("user_name asc"));
        assertThrows(IllegalArgumentException.class, () -> SqlUtil.escapeOrderBySql("create_time desc;drop"));
    }
}
