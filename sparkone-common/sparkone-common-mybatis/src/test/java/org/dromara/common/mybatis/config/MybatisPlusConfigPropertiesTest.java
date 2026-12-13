package org.dromara.common.mybatis.config;

import org.dromara.common.core.factory.YmlPropertySourceFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("dev")
@DisplayName("MyBatis Plus 默认配置测试")
class MybatisPlusConfigPropertiesTest {

    @Test
    @DisplayName("公共配置可独立解析 Mapper 扫描包占位符")
    void commonConfig_resolvesMapperPackagePlaceholder() throws Exception {
        PropertySource<?> source = new YmlPropertySourceFactory().createPropertySource(
            "common-mybatis",
            new EncodedResource(new ClassPathResource("common-mybatis.yml")));
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(source);

        String mapperPackage = environment.resolveRequiredPlaceholders("${mybatis-plus.mapperPackage}");

        assertThat(mapperPackage)
            .contains("org.dromara.system.mapper");
    }
}
