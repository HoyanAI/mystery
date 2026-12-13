# 变更记录

本文件只记录 mystery 自身的变更，不搬运 SparkOne 原仓库的业务变更记录。

## [1.0.0] - 未发布

- 从 SparkOne 培训考试仓库抽取为独立仓库（基线：next-wsy @ 9249c0b1），删除考试、学习、知识库问答、语音业务模块，数据库基线重写为只含系统表。
- 升级 undertow 到 2.3.25.Final、vue-i18n 到 11.4.29，修复依赖漏洞扫描报出的高危漏洞。
- 字段加密改为开启（AES，启动时校验密钥）；迁移守卫增加脚本命名与版本号检查。
- 升级到 Spring Boot 4.1.3：Web 容器由 Undertow 换成 Tomcat 11，JSON 由 Jackson 2 迁到 Jackson 3，Redisson 升到 4.6.1，MyBatis-Plus 3.5.17，springdoc 3.0.3，dynamic-datasource 4.6.0（顺带修复 CVE-2026-7045）。接口返回格式与升级前逐字段一致。
