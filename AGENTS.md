# AGENTS.md

AI 进入本仓库后必读的协作规则。`CLAUDE.md` 只是指向本文件的入口，两者不要各写一份。
本文件只放全仓底线和入口。具体模块怎么写，见 `.claude/skills/mystery-coding/`。

## 1. 项目定位与校验命令

- 定位：神秘访客（GS）管理系统。品牌客户委托检查门店服务，系统支持按轮发布检查任务、访问员到店取证填问卷、内部评分质检、向客户交付报告、申诉、出访问员工资表。
- 现状：**目前只有框架**（多租户、系统管理、租户管理、系统监控、登录），神访业务模块尚未建立。需求和方案见 `docs/mystery/README.md`。
- 神访业务只建一个后端模块 `sparkone-modules/sparkone-gs`，包名 `org.dromara.gs`，按子包分子域（如 `org.dromara.gs.store`）。表前缀 `gs_`，接口路径 `/gs/<资源>`，权限码 `gs:<资源>:<动作>`，字典类型前缀 `gs_`，Mapper XML 放 `src/main/resources/mapper/gs/`。
- 技术栈：Java 21、Spring Boot 4.1（Tomcat 11、Jackson 3）、MyBatis-Plus、Sa-Token、PostgreSQL 加 Flyway、Redis；后台前端 `web/` 是 Vue 3 加 Element Plus（pnpm）；移动端 `user-ui/` 是 Vue 3 加 Vant（npm）。
- 来源：2026-12-13 从 SparkOne 培训考试仓库抽取，上游是 RuoYi-Vue-Plus 5.4.0。已彻底分家，不要去原仓库同步代码。

校验命令（改了哪一块就跑哪一块，全部通过才算完成）：

| 改动范围 | 命令 |
|---|---|
| 后端 | `./mvnw -B -DskipTests package -P dev`，再 `script/ci/ci.sh backend` |
| 迁移脚本 | `script/ci/ci.sh migration-guard`；新增脚本后跑 `script/ci/ci.sh flyway-it ~/.mystery/it.env` |
| 后台前端 | `script/ci/ci.sh web`（安装、测试、构建、依赖审计） |
| 移动端 | `script/ci/ci.sh user-ui`；改了样式另跑 `cd user-ui && npm run check:ui` |
| 依赖变更 | `script/ci/ci.sh scan` |

`script/ci/ci.sh backend` 必须全部通过（BASELINE-001 已于 2026-12-13 修复）。出现任何失败都按自己的改动排查，不要当作既有问题放过。全量验证用 `script/ci/ci.sh all`，需要时加 `--with-it ~/.mystery/it.env`。

## 2. 分支与部署底线

- 长期分支只有三类：`main`（基线，不直接改）、`next`（唯一的测试与部署出口）、`next-<姓名>`（个人开发分支，从最新 `next` 拉出）。
- 现状：`main`、`next`、`next-jin` 已建立，pre-push 钩子已安装；远程仓库尚未配置。新分支由负责人建立，AI 不要自行创建。
- 禁止擅自新建、切换、强推或删除分支；日常只在当前的 `next-<姓名>` 上修改。
- 提交、合并到 `next`、推送远端、删除分支或 worktree、部署，都必须先经人确认。
- worktree 只用于线上紧急热修和多个子任务并行开发两种场景。合并验收后立即删除 worktree 和临时分支。
- 线上热修 24 小时内回流 `next`，并补一篇极简 devlog。

## 3. 文档读写

**开工时按需读，不要全量读：**

- 接手项目、跨模块改动、删除代码之前，先读 `docs/ARCHITECTURE.md`。
- 改不熟悉的模块、查回归、重构看起来奇怪的代码之前，按 `docs/ARCHITECTURE.md` 最后一列或用 `grep` 在 `devlog/` 里按关键词查找，从新到旧最多精读 1 到 3 篇。遇到标了“取代”的，跳过被取代的旧文。
- 做神访业务之前，读 `docs/mystery/02-实体与闭环梳理.md` 里对应的章节。涉及问卷时读 `docs/mystery/05-问卷模块方案_form-create.md`。

**准备提交、合入 `next`、或完成一个模块级任务时，主动判断是否要写 devlog：**

命中下面任意一条就写，否则跳过：

1. 模块级的新增、拆分、重构、删除。
2. 库表或迁移、鉴权、核心接口、环境变量、启动或部署方式有变更。
3. 高成本或隐蔽的排障。
4. 反直觉的刻意设计、临时绕过、客户或业务方的口头要求。
5. 线上紧急热修（写极简版）。
6. 验证后走不通并放弃的方案。

不写的情况：改错别字、微调样式和文案、一眼能看懂的小问题、纯格式化、未完成的中间提交。

命中时由 AI 代拟一篇 15 到 40 行的初稿，文件名和模板见 `devlog/README.md`，把“为什么这么改”和“口头约定”留给人确认。同时列出 `docs/ARCHITECTURE.md` 需要同步修改的 1 到 3 行。涉及新增环境变量时，提醒补 `sparkone-admin/src/main/resources/env-example.properties`。

**以源码为准：** 任何文档与当前源码冲突时，以源码、`grep` 和编译结果为准，并顺手修正文档。

## 4. 框架硬约束

这些是本框架特有、容易出错的地方。违反了通常不会编译报错，而是运行时出问题。

### 4.1 新增后端模块

新增后端模块要同时改 6 处，缺一处就会出现“启动正常但接口 404 或查不到 Mapper”。清单只在一处维护，见 `.claude/skills/mystery-coding/references/new-module.md`。

### 4.2 多租户

- 租户按行隔离。带 `tenant_id` 的表由框架自动加过滤条件，业务代码不要手写 `tenant_id = ?`。
- 神访的三层数据（见 `docs/mystery/02-实体与闭环梳理.md` 第 3 节）对应三种做法：
  - 租户级表：实体继承 `TenantEntity`，表带 `tenant_id`。
  - 平台级表（访问员、平台黑名单等）：实体继承 `BaseEntity`，表不带 `tenant_id`，并把表名加入 `application.yml` 的 `tenant.excludes`。
  - 交叉数据（邀请、答卷、结算条目等）：带 `tenant_id`，同时带访问员标识。
- 需要跨租户查询时用 `TenantHelper.ignore(...)`，需要以某个租户身份执行时用 `TenantHelper.dynamic(租户编号, ...)`。两者都要缩小到最小范围，不要包住整个方法。
- 用 `JdbcTemplate` 或手写 SQL 时不经过租户拦截器，必须在 SQL 里显式写租户条件。
- **当前请求拿不到租户编号时，`PlusTenantLineHandler.ignoreTable` 对所有表返回 true，即完全不过滤租户。** 访问员没有租户，访问员端查询只要漏写“本人”条件，就会查出所有租户的数据。必须逐个接口显式带上访问员标识。框架层的兜底方案（没有租户时默认拒绝）见 `docs/mystery/06-账号与租户方案.md` 第 3 节，实现之前这条只能靠人遵守。
- 账号与租户（2026-12-13 已确认，详见 `docs/mystery/06-账号与租户方案.md`）：内部员工是 `000000` 租户的后台用户，凭权限码 `system:tenant:switch` 切换品牌租户；客户账号是品牌租户里的后台用户，登录入口在 `web`，门店授权在服务层显式过滤；访问员是平台级的 `gs_visitor`，不属于任何租户，接口只放在 `/gs/m/**`。方案里的框架改动尚未实施，动手前先看第 5 节的顺序。
- 非默认租户的请求必须带 `X-Tenant-Code` 请求头，正常由反向代理按子域名注入。本地直接调接口时不带会返回 401。

### 4.3 数据库

- 所有表结构、菜单、字典变更都写成 Flyway 迁移脚本，放 `sparkone-admin/src/main/resources/db/migration/`。不要手工执行 SQL，不要改已有脚本。命名和写法见 `CODE_RULES.md` 第 3 节。
- 只支持 PostgreSQL。
- 迁移脚本改动后要先 `./mvnw clean`，否则 `target/classes` 里的旧脚本仍会被执行。
- 菜单用固定编号。框架已占用 1 到 2104，框架以后新增的菜单从 2105 起顺延，不超过 19999。神访菜单从 20000 起，每个子域占 1000 个编号，每个页面占 20 个，区段在 `docs/ARCHITECTURE.md` 第 5 节登记。
- 迁移脚本版本号用 `V{yyyyMMdd}.{开发者编号2位}{序号2位}`，合入 `next` 前必须大于 `next` 上已有的最大版本号，详见 `CODE_RULES.md` 第 3 节。
- 租户只能看到其套餐里勾选的菜单。新增菜单后，已有租户的套餐需要另行更新。

### 4.4 后端

- 分层：Controller 只做参数校验和响应封装，Service 放业务逻辑和事务，Mapper 只做数据访问。对象分三种：实体对应表，`*Bo` 接收入参并带校验注解，`*Vo` 返回给前端。
- 统一返回 `R<T>`，分页返回 `TableDataInfo<T>`。业务错误抛 `ServiceException`，不要自己拼错误响应。
- 每个接口都要有权限注解 `@SaCheckPermission("模块:资源:动作")`，增删改和导出加 `@Log`。不需要登录的接口要在 `application.yml` 的 `security.excludes` 登记，并说明原因。
- 定时任务用 Spring 的 `@Scheduled`，多实例去重用 Redisson 锁，参照 `TenantSsoSyncJob`。全局开关在 `SchedulingConfig`。
- 字段加密已开启：`mybatis-encryptor.enable: true`，算法 AES，密钥取环境变量 `MYBATIS_ENCRYPT_PASSWORD`（16、24 或 32 字节），启动时由 `EncryptorKeyValidator` 校验，不合法拒绝启动。**一旦有加密数据入库，就不能更换密钥**，否则旧数据无法解密。`@EncryptField` 字段只能做等值查询，模糊查询、排序、范围条件都无效。
- JSON 用 Jackson 3：`ObjectMapper`、`JsonNode`、序列化器等在 `tools.jackson.*` 包下，只有注解（`@JsonIgnore`、`@JsonFormat` 等）仍是 `com.fasterxml.jackson.annotation`。全局 `ObjectMapper` 不可变，要加序列化器或修改器就声明 `JacksonModule` 的 Bean，不要在启动后改它。`spring.jackson.use-jackson2-defaults` 保证接口返回格式与升级前一致，不要关掉。
- 过滤器、拦截器里不要调用 `request.getParameter` 读取业务参数：Tomcat 会因此解析整个 multipart 请求体。需要查询串参数时自己解析 `getQueryString()`。
- 单元测试必须带 `@Tag("dev")`（需要在生产配置下也跑的再加 `@Tag("prod")`），没有标签的测试不会被执行。根 `pom.xml` 默认跳过测试，要用 `script/ci/ci.sh backend` 跑。

### 4.5 前端

- 后台 `web/`：包管理器只用 pnpm。菜单和路由由后端下发，菜单的组件路径就是 `src/views/` 下的相对路径，所以新增页面必须同时加菜单迁移脚本。按钮权限用 `v-hasPermi`，权限码与后端注解一致。
- 移动端 `user-ui/` 是访问员端：包管理器只用 npm；登录的是访问员，不带租户；后端接口只能用 `/gs/m/**`。样式里的颜色必须用设计令牌，不能写死色值，`npm run check:ui` 会检查。
- 两个前端的写法差别很大，不要把后台的组件和工具直接搬到移动端。

## 5. 高危禁区

- 上线前必须轮换基线种子里的默认凭证：`sys_client` 的 `pc123`、`app123`、`visitor-change-me`，对象存储的 `ruoyi123`，管理员 `admin123`，并写进部署清单。
- 禁止把真实密钥、密码、内网主机账号、本机绝对路径提交进仓库。本机私有配置放 `~/.mystery/`。新增配置项先补 `env-example.properties`。
- 禁止连接或修改开发库 `mystery-local` 和测试库 `mystery_it` 以外的任何数据库。同一台数据库主机上还有其他项目的库，不要碰。
- `script/local/init-db.sh` 会清空整个库，只允许对 `mystery_it` 使用。
- 禁止在没有用 `grep` 和编译确认引用之前，删除公共模块的类或方法、表字段、兜底分支。
- 禁止修改、删除、重命名已有的 Flyway 脚本。
- 禁止把框架改动和神访业务改动放在同一个提交里。框架改动的提交 scope 写 `framework`，业务写 `gs` 或 `gs-<子域>`，规则见 `CODE_RULES.md` 第 6 节。
- 问卷结构里禁止保存可执行脚本，服务端保存时必须校验并拒绝，原因见 `docs/mystery/05-问卷模块方案_form-create.md` 第 3.6 节。
- 对访问员隐藏的题目，必须在服务端下发前从问卷结构里删掉，不能只在前端隐藏。

## 6. 资料入口

| 资料 | 位置 |
|---|---|
| 模块地图 | `docs/ARCHITECTURE.md` |
| 开发日志 | `devlog/`，规则和模板见 `devlog/README.md` |
| 编码技能 | `.claude/skills/mystery-coding/` |
| 测试技能 | `.claude/skills/mystery-testing/`，规则见 `docs/测试规范.md` |
| 开发规范 | `CODE_RULES.md` |
| 神访需求与方案 | `docs/mystery/README.md` |
| 启动与环境 | `README.md`，环境变量模板 `sparkone-admin/src/main/resources/env-example.properties` |
| 检查脚本 | `script/ci/README.md` |
| 部署 | `docs/deploy/部署手册.md`（另有上线检查清单、人工验收清单）；反向代理示例 `deploy/nginx/tenant-wildcard.example.conf` |
| 基础模块索引 | 暂未启用 |
