# 2026-12-13 | framework | 升级到 Spring Boot 4.1

- 作者：jin
- 模块：framework
- 影响路径：根 `pom.xml` 与各模块 pom、`sparkone-common-json`、`sparkone-common-redis`、`sparkone-common-translation`、`sparkone-common-sensitive`、`sparkone-common-web/filter/`、`sparkone-common-tenant`、`application.yml`
- 关键词：Spring Boot 4.1.3、Tomcat 11、Jackson 3、`tools.jackson`、`use-jackson2-defaults`、`TypedJsonJackson3Codec`、`NameMapper`、`PayloadTooLargeFilter`、`spring-boot-starter-flyway`、CVE-2026-7045

## 背景与改了什么
- 3.5 的开源维护 2026-06-30 结束，趁还没有业务代码时升级。规划和完整执行记录见 `docs/plans/2026-12-13-spring-boot-4-升级规划.md`。
- 容器 Undertow 换 Tomcat 11；Jackson 2 迁 Jackson 3；Redisson 4、MyBatis-Plus 3.5.17、springdoc 3、dynamic-datasource 4.6.0。

## 为什么选这个方案
- 4.1 而不是 4.2：参照仓库 `SparkOne2.0` 在 4.1 上跑过同一套第三方库；4.2 刚发布一个月。
- Tomcat 而不是 Jetty：Boot 默认容器，默认禁用 TRACE；参照仓库的 Jetty 没有定制，还踩过 WebSocket 空闲断开等坑。
- 直接迁 Jackson 3，不用 `spring-boot-jackson2` 过渡：过渡模块已弃用，Boot 4.2 起默认关闭 Jackson 2 探测，过渡只会多迁一次。

## 踩坑与代码外的约定
- Jackson 3 默认按字母排序字段，接口 JSON 会悄悄变。`spring.jackson.use-jackson2-defaults: true` 不要关；改 JSON 相关代码后用 `script/local/upgrade_baseline.py` 比对快照。
- Jackson 3 的 `ObjectMapper` 不可变，翻译修改器改为注册 `JacksonModule` Bean。
- Tomcat 在第一次 `getParameter` 时解析 multipart，超限异常会在过滤器里抛出、绕过全局异常处理。`PayloadTooLargeFilter` 必须是最外层过滤器；过滤器里不要用 `getParameter` 取业务参数。
- Redis 的 JsonMapper 用 `configureForJackson2()` 但关掉 `FAIL_ON_UNKNOWN_PROPERTIES`：`LoginUser.getLoginId()` 等只读属性会写进缓存，打开它会读不回 Sa-Token 会话，所有请求失败。
- Tomcat 用 `relaxed-query-chars` 放行未编码的 `[ ]`，否则 axios 传数组参数会 400。
- Flyway 必须用 `spring-boot-starter-flyway`，只引 `flyway-core` 时迁移静默不执行。
- Redisson 4 的 `NameMapper` 在顶层 `Config` 上设置；租户前缀靠 `TenantConfig` 在 `RedisConfig` 之后加载来覆盖。
- 没做：Redis 多态类型白名单（需先盘点缓存类型）、JustAuth 3、fastexcel 换 Fesod、升 4.2。

## 同步核对
- [x] 已核对 `docs/ARCHITECTURE.md`：定位行、`web`、`json` 两行已更新，启动入口行挂上本文件名
