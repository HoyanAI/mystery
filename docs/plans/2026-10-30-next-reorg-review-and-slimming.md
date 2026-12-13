# next-reorg 审查与瘦身建议

> 本文继承自 SparkOne 仓库，是升级改造阶段的历史审查记录。mystery 抽取时，考试、学习、知识库问答、语音业务模块已删除，文中涉及这些模块的条目已删除或改写；其余建议是否仍适用，以 mystery 的实际代码为准。

> - 日期：2026-10-30
> - 范围：`next-reorg` 相对基线 `778e524` 的全部改动（58 个提交，不含 lockfile 共 99 个文件），以及全仓库的冗余盘点
> - 方法：只读审查，没有修改代码，没有连库，也没有启动应用。下文结论都用 grep、`git` 或 jar 清单核实过；没有核实的会标「待确认」
> - 参照：`2026-10-30-next-reorg-execution-plan.md`

## 1. 结论

- **没有会导致构建、启动、登录或 CI 直接失败的严重缺陷。** 阶段 1、2 的安全加固和依赖升级，代码质量整体不错。校验器只在该触发的条件下触发；SqlUtil 不会误伤合法的排序参数；序列化器的线程安全问题、Redis 连接泄漏、退出登录后旧 token 仍可用等问题，都修对了。
- **有 1 个高危遗留，计划没有覆盖到：真实凭据仍硬编码在主配置和 Java 代码里**（见 2.1）。T1.4、T1.7 只清理了 dev 和 prod 配置，漏了 `application.yml` 和 `@Value` 的默认值。
- 瘦身方面，jar 共 173 MB，其中第三方库 164 MB。**体积主要在依赖，不在业务代码。** 收益最大的一项是 SnailJob（约 19 MB）。另外有不少零风险的残留可以直接清掉。

### 1.1 决策更新（2026-10-30）

用户已确认下面三项，已经写进执行计划，作为可执行任务：

| 事项 | 执行计划中的位置 | 说明 |
|---|---|---|
| CI 不依赖 GitHub | D-07 修订、T5.1 修订、T3.7 | 改为与平台无关的 `script/ci/ci.sh`，本机直接运行；删除 `.github/workflows/`。M5 随之消失 |
| 移除 SnailJob（3.2 的 B1） | D-16、D-17、T7.1 | `TenantSsoSyncJob` 改成 `@Scheduled`，默认关闭，并加分布式锁；生产是否开启见 D-17 |
| A 类清理中的 A1、A2、A3、A4、A6、A7、A8 | T7.2（后端与配置）、T7.3（前端） | 清理 SBA 时要注意 R-15：actuator 的凭据读的是 SBA 的配置项，必须先迁移到新配置项再删 |

2.1 的代码部分已由 T1.9 完成，轮换在 T1.2。还没有纳入执行计划的：A5、A9、A10、A11；M3、M4；B 类其余各项。

## 2. 审查发现

### 2.1 高危：硬编码的真实凭据（必须处理）

| 位置 | 内容 | 说明 |
|---|---|---|
| `sparkone-admin/src/main/resources/application.yml:209-210` | `simple-oss` 的 `OSS_ACCESS_KEY`、`OSS_SECRET_KEY` 默认值 | 看起来是真实密钥 |
| `application-prod.yml:196-197` | Gitee 的 client-id 和 secret 默认值（64 位十六进制） | 可能是上游公开的演示值，但其他 16 个社交登录都已清空，这里风格不一致 |
| `application-prod.yml:176` | `MAXKEY_CLIENT_ID:876892492581044224` | 上游示例值 |

建议：

1. 默认值全部改成空（`${X:}`），同时补进 `env-example.properties`。以下变量目前都没有列出：`OSS_*`。
2. 这些凭据已经进入 git 历史，要并入 R-07 和 T1.2 的轮换清单。`origin/next-reorg` 已经推送，远端同样能看到。
3. 清空之前要确认：dev 或 prod 有没有依赖这些默认值在运行。如果有，必须先注入对应的环境变量。

### 2.2 中低风险

| # | 位置 | 问题 | 建议 |
|---|---|---|---|
| M1 | `TenantSsoSyncJob` | 租户 SSO 同步只能由 SnailJob 调度，而 dev 和 prod 都是 `snail-job.enabled=false`。所以这个同步任务目前**根本不会执行**。这是原有问题，不是本次引入的 | 先确认生产是否需要这个同步。要的话，改成 `@Scheduled`（项目已经开启了 Spring 调度），这样也为去掉 SnailJob 扫清障碍（见 3.2 的 B1） |
| M2 | `GlobalExceptionHandler` | 未捕获的 RuntimeException 统一返回「发生未知异常，请联系管理员」（来自上游 S-02）。抽查过，业务层的关键提示都已转成 `ServiceException`，没发现会丢提示的路径 | 维持现状。T5.2 回归时，如果发现某个接口的提示变成了通用文案，在那个接口里单独转换 |
| M3 | `script/local/run-sql.sh:9` | 写死了 `postgresql-42.7.5.jar`，而 pom 已经升到 42.7.14；换一台机器、本地 `.m2` 里没有旧版时会失败 | 改成通配，或者从 `PGJDBC_JAR` 读取 |
| M4 | `script/local/init-db.sh:10-13` | 删库安全闸只校验库名，不校验主机；第 10 行的 `DB_URL_UNPARSED` 是没用的变量 | 增加主机白名单（localhost 和 D-11 的局域网地址） |
| M5 | `.github/workflows/ci.yml:77-79` 与 `web/package.json` | `pnpm/action-setup` 的 `version` 和 `packageManager` 同时指定了版本。部分版本的 action 会报「Multiple versions」（**待确认**，第一次在 GitHub 上运行时才能看出来） | 删掉 ci.yml 里的 `version`，以 `packageManager` 为准 |
| M6 | 部署 | 生产缺少 `SA_TOKEN_JWT_SECRET` 或 `SOCIAL_STATE_SECRET` 时**拒绝启动**；缺少 `MONITOR_*` 时，actuator 一律返回 401 | 计划里已经要求写进 T5.3。再强调一次：如果探针不带 Basic 认证，上线就会失败 |

### 2.3 已核实没有问题的要点（节选）

- 根 pom 里，netty 和 jackson 的 BOM 放在 Boot BOM 之前导入，覆盖生效；没有重复声明。换 okhttp 4 没有丢类。
- `api-decrypt` 只在 `enabled=true` 时才校验密钥；dev 和 prod 都关着，不会误触发。
- `SecurityConfig` 强制设 JSON 的 Content-Type，不影响 SSE：SSE 路径本来就被排除在拦截之外。
- Dockerfile 的 jar 名、JDK 21、`ip2region_v4.xdb` 的文件名都和代码一致。
- CI 的 migration-guard 逻辑正确；测试 profile 配置合理（R-13 已登记的问题除外）。

## 3. 冗余与瘦身

### 3.1 A 类：可以直接清理（不影响功能）

| # | 内容 | 证据 | 收益 |
|---|---|---|---|
| A1 | **Warm-Flow 残留**：根 pom 里的版本号和 dependencyManagement 两项；`application.yml` 和 `application-dev.yml` 的 `warm-flow:` 段；免鉴权路径 `/warm-flow-ui/config`；`common-core` 的 `WorkflowService` 接口和 `SysTenantServiceImpl:228-232` 的分支；前端 `web/src/api/workflow/`、`web/src/components/Process/` | 没有任何模块依赖它；`WorkflowService` 没有实现类；前端这些文件只互相引用；后端没有 `/workflow` 接口 | 去掉死代码和一处免鉴权入口 |
| A2 | **Spring Boot Admin 残留**：根 pom 的 `spring-boot-admin.version` 和两个 `de.codecentric` 条目；dev 和 prod 的 `spring.boot.admin.client` 段；前端 `VITE_APP_MONITOR_ADMIN` | 没有任何模块依赖它 | 纯清理 |
| A3 | **`sparkone-common-websocket` 整个模块** | 除模块自身外，没有任何代码引用 `WebSocketUtils`；后端和前端的开关都是关着的；计划 B-16 也写了「没在用」 | 少 9 个类，少一套推送通道；顺带去掉它误带进来的 `spring-boot-starter-tomcat` |
| A4 | `application-dev.yml` 末尾的「功能开关配置」块（约 264-330 行） | 除 `api-decrypt.enabled=false` 外，其余项和 `application.yml` 逐项相同 | 少约 60 行重复配置 |
| A5 | `application-dev.yml` 里注释掉的 slave、oracle、sqlserver 数据源示例 | 上游模板遗留，项目只用 PostgreSQL | 降低配置噪声 |
| A6 | dev、prod 的 `tencent.cloud.*` 和 env-example 里的 `TENCENT_*` | Java 里没有任何地方读取 | 避免误导 |
| A7 | 前端无用依赖：`web` 的 `@vue-flow/*`（4 个）、`js-cookie` 和 `@types/js-cookie`；`user-ui` 的 `postcss-px-to-viewport` | `src` 里没有引用；`vite.config.ts:48` 的 vue-flow 分包规则要一起删 | 安装和构建更快 |
| A8 | `web/src/assets/images` 下 4 张无引用大图（`ChatGPT Image …png`、`login-background.png/.jpg`、`bg.png`） | 按文件名检索 `src`、`index.html`、`vite.config.ts`，都没有引用 | 仓库少约 6.3 MB |
| A9 | `i18n/messages_zh_CN.properties` | 和 `messages.properties` 逐字节相同 | 小 |
| A10 | `logback-plus.xml` 里注释掉的 skywalking 块；Dockerfile 里 skywalking 和「贝尔实验室」之类的上游注释 | 纯注释 | 小 |
| A11 | `application.yml` 的 `api-decrypt.enabled: true` 改成 `false`，删掉 dev 和 prod 里的覆盖 | 实际生效的值一直是 false；默认写 true，没有 profile 时反而会误开 | 避免误开 |

A1 到 A3 改的是 pom 和模块结构，做完要跑一次 `./mvnw package`，再做启动冒烟。

### 3.2 B 类：需要人确认后再删

按收益从大到小排列。

| # | 内容 | 现状 | 收益 | 需要回答的问题 |
|---|---|---|---|---|
| B1 | **SnailJob（`sparkone-common-job`）** | 只有 `TenantSsoSyncJob` 一个使用方，dev 和 prod 都是关着的 | **jar 少约 19 MB**（grpc-netty-shaded 10.1、zstd-jni 7.1、protobuf 1.8），同时去掉 R-11 和 R-12 两项风险 | 生产是否部署过 SnailJob 服务端？租户 SSO 同步改成 `@Scheduled` 是否可以接受？（与 M1 联动） |
| B2 | ip2region 数据文件（10.4 MB） | 用于登录日志和操作日志里的归属地 | jar 少约 10 MB | 归属地还有人看吗？不看就删掉这个功能；要保留就改成部署时挂载的外部文件 |
| B3 | springdoc 带进来的 Kotlin | `kotlin-reflect` 3.1 MB 加上 `jackson-module-kotlin`；项目里没有 Kotlin 代码（`kotlin-stdlib` 是 okhttp 4 需要的，要保留） | 约 3.5 MB | 需要排除这两个依赖后启动一次，并验证 `/v3/api-docs` |
| B4 | 邮件和短信（`mail`、`sms`），以及 `SmsAuthStrategy`、`EmailAuthStrategy`、`XcxAuthStrategy` | 两个前端都没有调用验证码接口和这些登录方式 | 约 1.5 MB，外加两个模块 | 有没有小程序或外部客户端在用短信、邮箱、小程序登录？生产 `sys_client` 表里有没有配置这几种 grant_type？ |
| B5 | SSE 推送模块（`sparkone-common-sse`） | 4 个调用点在关闭状态下都是空操作。注意：Spring 自带的 `SseEmitter` 不受影响 | 减少一个模块 | 站内实时提醒，以后要不要开启？ |
| B6 | 社交登录配置 | prod 配了约 22 个 provider；按文档，实际只用到 MaxKey、TopIAM，加上自研的企微 | 删掉约 80 行 yml | 生产到底启用了哪几个第三方登录？ |
| B7 | dev 和 prod 配置合并 | snail-job、mail、sms、justauth、ai.evaluation、redisson 这几块结构相同，只有默认值不同 | dev 和 prod 各自可以少一半左右 | 是否接受骨架统一放在 `application.yml`、各 profile 只写差异的结构？（注意：列表类配置会整个被替换） |
| B8 | 接口加密和字段加密（`encrypt` 模块和 BouncyCastle） | 生产全部关着，但有 5 个接口带 `@ApiEncrypt`，1 个字段带 `@EncryptField` | 最多约 9 MB | 与 D-09、D-12、U-02 冲突，要先回答「生产到底开没开」，**建议放在最后处理** |
| B9 | `ThirdPartyIntegrationController`（`/api/integration/**`，免鉴权） | 两个前端都没有调用 | 少一处对外的免鉴权接口 | 有没有外部系统在调用它？ |
| B10 | 不该进版本库的文件：`.claude/settings.local.json`、`.vscode/`（包含个人的 ps1 脚本） | 原仓库已被 git 跟踪 | 仓库更干净 | 团队是否共用这些文件？不共用就不带入（mystery 抽取时未带入 `.claude/settings.local.json`） |
| B11 | 非 PostgreSQL 的 SQL 脚本：`script/sql/update/oracle`、`update/sqlserver`、MySQL 版 `update_5.x` | 项目只用 PostgreSQL，本地初始化也没用到它们 | 减少目录噪声 | 执行计划 0.4 规定「只归档、不删除」，这些能不能破例直接删？ |
| B12 | 前端脚手架遗留：`FileUpload`、`ThirdPartyIframe`、`iFrame` 组件，`RuoYiDoc`、`RuoYiGit` 外链按钮，`web/html/ie.html`、`web/bin/*.bat`、`package-prod.bat`；未使用的环境变量 `VITE_APP_SNAILJOB_ADMIN` | 静态检索没有引用（组件可能被自动注册后动态使用，删除前要跑一次构建和页面冒烟） | 小 | 团队里有没有人用 Windows 的 bat 脚本？ |
| B13 | 图标方案 | 同时有 `@element-plus/icons-vue`、`unplugin-icons` 加 `@iconify/json`（全量图标集）、SVG sprite 三套 | 安装体积明显变小 | 把 `@iconify/json` 换成只含 ep 图标的 `@iconify-json/ep` 即可，风险很低 |
| B14 | `docs/plans` 下已完成的历史计划（约 40 份，约 1 MB） | 大多已经落地 | 文档更清楚 | 要不要移到 `docs/archive/`？ |

### 3.3 C 类：建议保留

- **公共模块**：core、json、redis（含 Redisson、Caffeine、Lock4j）、satoken、security、tenant、mybatis、log、web、oss、excel、translation、sensitive、idempotent、ratelimiter、doc、social。都有明确的业务用途。
- **dynamic-datasource**：只配了一个数据源，但 mybatis 和租户模块深度依赖它，去掉的风险大于约 0.2 MB 的收益。
- **WebFlux**：原仓库只有已删除的知识库问答模块在用；mystery 中是否还需要，以实际依赖树为准。
- **多套 JSON 库和 HTTP 客户端**（fastjson 由 JustAuth 引入，另有 hutool、jackson、okhttp、WebClient）：统一的成本高于收益，二期升级 JustAuth 3 时，fastjson 会自然去掉。

## 4. 建议的执行顺序

```mermaid
flowchart LR
  S["2.1 清理硬编码凭据<br/>并轮换"] --> A["3.1 A 类清理<br/>一次提交，跑完整构建和冒烟"]
  A --> Q["向负责人确认<br/>B1、B2、B4、B6"]
  Q --> B["B 类按收益逐项做<br/>SnailJob → ip2region → Kotlin → 邮件短信"]
  B --> L["B8 加密模块<br/>B7 配置合并<br/>放到最后"]
```

1. **立刻做**：2.1（凭据）。这是安全问题，建议作为 T1.9 加进执行计划。
2. **一期顺带做**：A 类（A1–A11）和 M3–M5，属于低风险的纯清理，可以作为一个「reorg 瘦身」任务放在 T5.2 回归之前，让回归一起覆盖。
3. **确认后做**：B 类。B1（SnailJob）收益最大，而且能同时关掉两项风险，建议优先确认。

## 5. 待人工回答的问题汇总

1. `simple-oss`、Gitee 的默认凭据是否仍然有效？清空默认值之前，dev 和 prod 环境是否已经注入了对应的环境变量？
2. 租户 SSO 同步（`TenantSsoSyncJob`）在生产需要定时执行吗？生产有没有 SnailJob 服务端？
3. 登录日志里的「登录地点」还有用吗？
4. 生产实际启用了哪些第三方登录？有没有客户端在用短信、邮箱、小程序登录？
5. `/api/integration/**` 有没有外部调用方？
6. SSE 站内提醒、接口加密、字段加密，以后会不会开启？
7. 非 PostgreSQL 的 SQL 脚本能否直接删除？`.claude/`、`.vscode/` 是否撤出版本库？
