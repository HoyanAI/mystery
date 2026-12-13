# Spring Boot 3.5 → 4.x 升级规划

日期：2026-12-13　状态：已完成（2026-12-13），执行记录见第 8 节

依据：本仓库源码扫描；参照仓库 `SparkOne2.0`、`sparkone-guanfu`（都运行在 Boot 4.1.0）；原仓库的二期计划 `docs/plans/2026-10-30-next-reorg-execution-plan.md` 第 4 节（当时按带考试模块的大仓库估算，约 30 人天）；Spring 官方迁移指南和发布说明。

## 1. 结论

1. **建议现在就升级，在开发神访业务之前。** 理由有三：
   - 3.5 的开源维护已于 2026-06-30 结束，神访要存身份证号和客户数据。
   - 本仓库还没有业务代码，Jackson 和配置相关的改动面是最小的时候。
   - 还没有生产环境，不存在 Redis 旧缓存要迁移、线上灰度这些问题。
2. **目标版本建议 4.1.x 的最新补丁版。**
   - 两个参照仓库都在 4.1 上，Sa-Token、MyBatis-Plus、Redisson 这套组合在 4.1 上实际跑过。
   - 4.2.0 刚发布一个月，这套组合在 4.2 上没有人验证过。
   - 4.1 的开源维护到 2027-07；从 4.1 升到 4.2 是小版本升级，可以在 2027 年上半年再做。
3. **工作量约 10 到 13 人天**，比原计划的 30 人天少得多。原因是：
   - 考试、学习等业务模块已经不在了，SnailJob、Warm-Flow、Spring Boot Admin 也早已移除。
   - Jackson 的改动面从 40 个文件降到 24 个。
4. **最大的两块是 Jackson 3 和更换 Web 容器**，其余主要是改依赖坐标和改包名，编译器会把位置一一指出来。
5. **多租户模块受影响很小。** 依赖的外部接口基本都在，只有 Redisson 的 `NameMapper` 改了包，另外要注意租户拦截器在拦截器链里的位置。但参照仓库没有租户模块，这部分只能靠我们自己的测试兜底。

## 2. 版本与支持期

| 版本 | 状态 | 开源维护截止 |
|---|---|---|
| 3.5 | 当前所用，最后一个补丁版 3.5.16 | 2026-06-30（已结束） |
| 4.0 | | 2026-12-31 |
| 4.1 | 2026-06 发布，参照仓库在用 | 2027-07（按官方的 13 个月规则推算） |
| 4.2 | 2026-11-19 发布 | 约 2027-12（按同一规则推算） |

## 3. 改动范围

### 3.1 依赖

| 类别 | 改动 | 依据 |
|---|---|---|
| Boot 自身 | `spring-boot.version` 改为 4.1.x | |
| 改名的 starter | `web` 改为 `webmvc`，`aop` 改为 `aspectj`，`test` 改为 `test-classic`；只引入 `flyway-core` 改为 `spring-boot-starter-flyway`。**漏改 Flyway 的话，迁移脚本会静默不执行** | 官方迁移指南 |
| 第三方 starter 换成 Boot 4 版 | `sa-token-spring-boot4-starter`（1.45.0，版本不变）；`mybatis-plus-spring-boot4-starter` 3.5.17；`dynamic-datasource-spring-boot4-starter` 4.5.0 | 参照仓库 pom |
| 大版本升级 | Redisson 3.52 升到 4.6.x；springdoc 2.8 升到 3.0.x；AWS SDK 2.28 升到 2.48 | 参照仓库 pom |
| 删掉的版本覆盖 | 根 pom 里放在 Boot BOM 之前的 `netty-bom`、`jackson-bom`、undertow 三项，以及 PostgreSQL 驱动的显式版本。不删的话，会把 Boot 4 需要的版本盖掉 | 原二期计划 R-30 |
| 顺手清理 | 源码里没有用到的 Guava、Velocity、anyline | 依赖矩阵 |
| 不动 | lock4j 2.2.7、sms4j 3.3.5、ip2region、therapi、BouncyCastle、MyBatis 3.5.19 | 参照仓库在 4.1 上用的是同一版本 |
| 暂不动 | fastexcel 1.3.0（不依赖 Spring；参照仓库换成了 Apache Fesod，要改约 52 个文件，与这次升级无关）；JustAuth 1.16.7（不依赖 Spring；3.x 换了发布方，有供应链疑问，单独评估） | |
| 待实测 | p6spy 3.9.1，只在开发环境用，2020 年后没有新版本。不能用就去掉 | |

### 3.2 源码

| 项 | 命中 | 做法 | 难度 |
|---|---|---|---|
| Jackson 2 → 3 | 24 个文件 67 条 import（生产代码 19 个文件）；4 个自定义序列化器（翻译、脱敏、大数字、日期）；`JacksonConfig`、`JsonUtils`、`RedisConfig` | **直接迁到 Jackson 3，不走 `spring-boot-jackson2` 过渡。** 过渡模块已被标为弃用，Framework 7.1（即 Boot 4.2）会默认关闭对 Jackson 2 的自动探测，过渡只会多做一次。`JacksonConfig`、`JsonUtils`、`RedisConfig` 可以参照参照仓库的写法；翻译模块只做接口平移，不照搬参照仓库的重构 | 高 |
| Web 容器 | `UndertowConfig` 和 `server.undertow.*`：允许 1GB 上传、10 分钟解析超时、禁用 TRACE 等方法、WebSocket 缓冲、虚拟线程 | 换容器，见 7.2。要重新实现上传上限、超时，以及超限时返回 413 的 JSON。超限异常发生在请求进入控制器之前，`@ControllerAdvice` 接不到，要用 `HandlerExceptionResolver` 或容器层处理（参照仓库踩过这个坑） | 中 |
| 自动配置类改包 | 7 个文件、8 个类，例如 `RedisAutoConfiguration` 改为 `DataRedisAutoConfiguration`，`ServerProperties` 改为 `org.springframework.boot.web.server.autoconfigure` | 编译驱动，新包名以参照仓库和 4.1 的 jar 为准。`TaskExecutionAutoConfiguration`、`Threading` 的新位置待查 | 低 |
| springdoc 3 | `SpringDocConfig` 和自写的 `OpenApiHandler` | 参照仓库对文档模块做了重写。我们先尽量平移，平移不了再按参照仓库的结构重写 | 中 |
| Redisson 4 | `KeyPrefixHandler`、`TenantConfig` 的 `NameMapper` 改包；编解码器改为 `TypedJsonJackson3Codec`；多态类型校验改为白名单 | 参照 `SparkOne2.0` 的 `RedisConfig`。`TenantConfig` 里通过反射取 `singleServerConfig` 的写法要确认在 4.x 下还能用，建议改为在顶层 `Config` 上统一设置 | 低到中 |
| Sa-Token 上下文过滤器 | 无 | 照参照仓库补注册 `SaTokenContextFilterForJakartaServlet`，并覆盖 ASYNC、ERROR 两种分发。否则 SSE 的异步分发里取不到登录态 | 低 |
| MyBatis-Plus 拦截器链 | `MybatisPlusConfig` | 保持“租户拦截器排第一位”。不照搬参照仓库的 `InnerInterceptorContributor`，它的插入位置排在数据权限之后 | 低 |
| Hibernate Validator 9 | 3 个文件（`ValidatorConfig`、两个登录对象用的 `@Length`） | 编译验证 | 低 |
| 测试 | 没有 `@MockBean`；3 个 `@SpringBootTest` | 编译验证 | 低 |

### 3.3 配置

- 删除 `server.undertow.*`，换成新容器的等价配置。
- 核对 `spring.jackson.*`：Boot 4 把部分读写开关挪到了 `spring.jackson.json.*` 下。
- 仓库已经引入 `spring-boot-properties-migrator`，升级后看启动日志里的改名提示，全部处理后再去掉这个依赖。
- 前端（`web`、`user-ui`）不需要改代码，前提是接口返回的 JSON 格式不变，这一点由 4.2 节的接口快照保证。

## 4. 风险与对策

| # | 风险 | 对策 |
|---|---|---|
| R1 | **Jackson 3 默认行为变化，接口返回的 JSON 悄悄变了**，比如字段顺序、日期格式、`null` 的处理、长整数是否转字符串。前端不报错，只是显示不对 | 升级前先给关键接口录一份返回快照（登录、用户信息、菜单路由、分页列表、租户、字典），升级后逐字段比对。差异逐条决定：修正，或者确认接受 |
| R2 | Flyway 静默不执行 | 用 `spring-boot-starter-flyway`；`flyway-it` 必须通过，并检查启动日志里确实出现了迁移记录 |
| R3 | 租户隔离被破坏，参照仓库没有租户模块，没有现成验证 | 升级前先补“租户 A 看不到租户 B 的数据”的集成测试，作为升级的验收门槛 |
| R4 | 换容器后大文件上传、超时、SSE 的行为变化 | 实测：上传 500MB 和 1GB 的文件；超过上限时返回 413；SSE 推送正常、不被提前断开 |
| R5 | 依赖版本过时（参照仓库是 11 月的数据） | 动手前在 Maven Central 核对补丁版本，优先选参照仓库已验证的小版本线上的最新补丁 |
| R6 | 升级和业务开发交织，出了问题分不清来源 | 升级期间不开始神访业务；按第 5 节分步提交，每步都要通过检查 |

## 5. 实施步骤

在 `next-jin` 上按步骤提交，每步都通过“编译加 `ci.sh backend`”之后再进入下一步。全部完成后合入 `next`。

```mermaid
flowchart LR
    S0["0 基线<br/>接口快照<br/>租户隔离测试"] --> S1["1 Boot 3.5 上<br/>先升能升的<br/>第三方库"]
    S1 --> S2["2 升 Boot 4.1<br/>starter 改名<br/>换容器"]
    S2 --> S3["3 Jackson 3<br/>Redisson 4"]
    S3 --> S4["4 springdoc 3<br/>收尾清理"]
    S4 --> S5["5 全面回归<br/>写 devlog"]
```

| 步骤 | 内容 | 验收 | 人天 |
|---|---|---|---|
| 0 基线 | 关键接口的 JSON 快照脚本（放进 `script/local/`）；租户隔离的集成测试；记录启动时间和内存作为对比 | 在 3.5 上全部通过，快照存档 | 2 |
| 1 预升级 | 在 Boot 3.5 上先升 Hutool、Lombok、mapstruct-plus；清理没用到的依赖 | `ci.sh all` 通过 | 0.5 |
| 2 升 Boot | `spring-boot.version` 改为 4.1.x；改 starter 坐标；删版本覆盖；换容器并迁移 `UndertowConfig` 的功能；自动配置类改包；补 Sa-Token 上下文过滤器；`NameMapper` 改包。这一步 Jackson 会暂时编译不过，先只做到能编译的程度 | `package` 通过 | 3 |
| 3 Jackson 3 | 基础层（json、redis、translation、sensitive、web）加上业务层的 import 迁移；4 个序列化器改用新接口；Redisson 编解码器改用 Jackson 3 | `ci.sh backend` 通过；接口快照比对无意外差异 | 3 |
| 4 收尾 | springdoc 3；Flyway starter；`properties-migrator` 提示清零；p6spy 去留 | 接口文档页面可以打开；启动日志没有改名警告 | 1.5 |
| 5 回归 | `ci.sh all --with-it`；启动加 `script/local/smoke.sh`；后台登录、菜单、租户切换、用户增删改查；移动端登录；大文件上传；SSE；对比启动时间和内存 | 全部通过，结果记入 `docs/测试问题跟踪.md` | 2 |
| | | | **约 12** |

## 6. 不在本次范围

- 升到 4.2：等 4.1 稳定，并且参照仓库或社区确认这套组合在 4.2 上可用之后再做，预计在 2027 年上半年。
- fastexcel 换成 Apache Fesod、JustAuth 升级到 3.x：各自单独评估。
- 照搬参照仓库在 Boot 4 之外做的重构，比如翻译模块的字段增强、文档模块的解析器、`PlusSpringCacheManager` 的参数化缓存名。

## 7. 已确认的决定（2026-12-13）

| # | 事项 | 决定 |
|---|---|---|
| 7.1 | 目标版本 | 4.1.x 最新补丁版 |
| 7.2 | Web 容器 | Tomcat 11。Boot 默认容器，默认禁用 TRACE，上传上限、超时、虚拟线程都有标准配置项 |
| 7.3 | 时机 | 先升级，再实施 `06-账号与租户方案` 里的框架改动 |
| 7.4 | Jackson 过渡 | 直接迁到 Jackson 3，不用过渡模块 |

## 8. 执行记录（2026-12-13）

实际用时约半天，远少于估计的 12 人天。主要原因是参照仓库提供了大部分新写法，测试和快照脚本让每一步都能马上验证。

| 步骤 | 结果 |
|---|---|
| 0 基线 | `script/local/upgrade_baseline.py`：20 个接口快照、6 项租户隔离检查。在 3.5 上连录两次零差异 |
| 1 预升级 | Hutool 5.8.47、Lombok 1.18.46、mapstruct-plus 1.5.1；删除未使用的 Guava、Velocity、anyline |
| 2+3 合并 | Jackson 2 不在类路径上后无法单独编译，升级 Boot 与迁移 Jackson 3 合为一步 |
| 4 收尾 | springdoc 3 只需改一个 import；Flyway starter 生效；`properties-migrator` 无改名提示；p6spy 3.9.1 在 Boot 4 下可用，保留 |
| 5 回归 | `ci.sh all --with-it` 全部通过；快照与 3.5 逐字段零差异；6 项隔离检查通过；Redis 键带租户前缀；40MB 上传成功、55MB 返回 413 JSON；TRACE、TRACK 返回 405，CONNECT 被 Tomcat 以 501 拒绝；SSE 连接、断开正常 |

最终版本：Boot 4.1.3（Spring Framework 7、Tomcat 11.0.27、Jackson 3.1.8、Flyway 12）、Sa-Token 1.45.0、MyBatis-Plus 3.5.17、dynamic-datasource 4.6.0、Redisson 4.6.1、springdoc 3.0.3、AWS SDK 2.48.1。

与规划不同的地方：

| 项 | 规划 | 实际 | 原因 |
|---|---|---|---|
| dynamic-datasource | 4.5.0 | 4.6.0 | 4.5.0 及以下有 CVE-2026-7045（SpEL 注入，中危）。本仓库只用静态 `@DS("master")`，实际不可利用，升级后扫描清零 |
| Redis 多态类型校验 | 改为白名单 | 保持放行全部子类型，行为同升级前 | 缓存里有 Sa-Token 会话、Hutool `Dict` 等第三方类型，白名单漏一个就在运行时反序列化失败，需先盘点，另行处理 |
| Sa-Token 上下文过滤器 | 照参照仓库补注册 | 未加 | SSE 的连接、关闭在本仓库实测无上下文报错，不做无依据的改动 |
| springdoc | 可能要重写文档模块 | 只改一个 import | 本仓库的定制没有用到 springdoc 3 删除的接口 |
| 自动配置类改包 | 7 个文件 | 6 个文件 | `TaskExecutionAutoConfiguration` 仍在原包 |

升级中发现并修复的问题：

1. **Jackson 3 默认按字母顺序输出字段**，快照比对报出 237 处字段顺序变化。开启 `spring.jackson.use-jackson2-defaults` 后零差异。
2. **上传超限返回 500 而不是 413。** Tomcat 在第一次 `getParameter` 时解析 multipart 请求体，开发环境的租户兜底参数和 Sa-Token 取令牌（开启了 is-read-body）都会触发，异常发生在 DispatcherServlet 之前。新增最外层的 `PayloadTooLargeFilter` 统一返回 413 JSON，`TenantResolveFilter` 改为只从查询串取参数。
3. **Redisson 4 提示 `nameMapper` 设在单机或集群配置上已弃用**，`RedisConfig` 和 `TenantConfig` 都改为在顶层 `Config` 上设置，租户前缀仍然覆盖普通前缀（Redis 键已核对）。

4. **独立代码审查（Sonnet 子代理，只看 diff）发现并已修复：**
   - 翻译模块的 `JacksonModule` Bean 原为实例方法，创建 JsonMapper 时会连带提前创建所有翻译实现，有循环依赖隐患，改为 `static`。
   - Redis 自建的 JsonMapper 没有沿用 Jackson 2 的默认值，补上 `configureForJackson2()`。随之打开的“遇到未知字段报错”导致 Sa-Token 会话读不回来（`LoginUser.getLoginId()` 是只读计算属性），实测发现后关掉该项，与升级前一致。
   - 两个 Redisson 定制器加显式 `@Order`，租户前缀的覆盖不再依赖配置类加载顺序。
   - Tomcat 默认对查询串里未编码的 `[ ] { } |` 返回 400，原 Undertow 放行；axios 默认会写出未编码的方括号，配置 `relaxed-query-chars` 放行。
   - `PayloadTooLargeFilter` 改用 `reset()`、兼容内层已用 `getWriter` 的情况、补分片数超限；`queryParam` 遇非法编码不再抛异常；敏感和翻译处理器的回退分支改用与 Jackson 2 等价的次级上下文化。
   - 审查提出的“过滤器前提是否成立”已用真实超限请求证实；“尾斜杠不再匹配”是 Spring 6（Boot 3）就有的默认值，不是本次引入。

性能：启动时间 3.7 秒 → 3.8 秒；空载内存（RSS）669MB → 711MB。
