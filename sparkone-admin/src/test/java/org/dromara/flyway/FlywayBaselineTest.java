package org.dromara.flyway;

import org.dromara.DromaraApplication;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Flyway 空库集成测试。只允许连接专用库 mystery_it，由 script/ci/ci.sh flyway-it 先清空再执行。
 */
@Tag("it")
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql://[^/]+/mystery_it(\\?.*)?")
@SpringBootTest(classes = DromaraApplication.class, properties = {
    "spring.data.redis.host=127.0.0.1",
    "spring.data.redis.port=${REDIS_PORT:6380}",
    "spring.data.redis.password=${REDIS_PASSWORD:localredis}",
    "spring.data.redis.database=9",
    "captcha.enable=false",
    "mail.enabled=false"
})
class FlywayBaselineTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @Test
    @DisplayName("空库启动后全部迁移都执行成功，应用上下文正常加载")
    void allMigrationsApplied() {
        MigrationInfo[] all = flyway.info().all();
        assertTrue(all.length >= 2, "至少有 V1、V2 两个迁移");
        assertEquals(0, flyway.info().pending().length, "不应该有未执行的迁移");
        assertTrue(Arrays.stream(all).allMatch(m -> m.getState().isApplied() && !m.getState().isFailed()),
            "每个迁移都应该执行成功");
    }

    @Test
    @DisplayName("种子数据里有超管账号和菜单")
    void seedDataLoaded() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertEquals(1, jdbc.queryForObject("select count(*) from sys_user where user_name = 'admin'", Integer.class));
        assertTrue(jdbc.queryForObject("select count(*) from sys_menu", Integer.class) > 0);
    }
}
