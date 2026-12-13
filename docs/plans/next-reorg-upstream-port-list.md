# 上游 RuoYi-Vue-Plus 5.4.0 → 5.6.2 移植清单（T2.8 步骤 1–2）

> 状态：T2.8 步骤 3 已执行，「是否移植」列已追加处理结果（已移植 / SKIP / 待决策）。依赖适配项（D-xx）仍由 T2.1–T2.5 处理；D-15（ip2region 国家码）已在 `c592490` 处理。
> 编制日期：2026-10-30　基线：`next-reorg`@fdf9581　上游：`dromara/RuoYi-Vue-Plus` tag `v5.4.0`（aa39c509）→ `v5.6.2`（9a862d75）
> 约定：上游路径 `ruoyi-common/ruoyi-common-X` ↔ SparkOne `sparkone-common/sparkone-common-X`；`ruoyi-modules/ruoyi-system` ↔ `sparkone-modules/sparkone-system`；`ruoyi-admin` ↔ `sparkone-admin`。Java 包名不变（`org.dromara.*`），表中 SparkOne 路径只写模块名与类名。

## 0. 方法与基线结论

**范围**：上游 `v5.4.0..v5.6.2` 共 445 个提交；其中触及 `ruoyi-common/*`、`ruoyi-modules/ruoyi-system/*`、`ruoyi-admin`、根 pom 的非合并提交 **271 个**，涉及 **214 个文件**（`git diff --name-status v5.4.0 v5.6.2` 取全量，没有用受 300 条上限的 compare API）。`ruoyi-demo`、`ruoyi-gen` 模板、`ruoyi-job`、`ruoyi-workflow` 按约定忽略（SparkOne 本来就没有 workflow / demo 模块）。

**SparkOne 与 5.4.0 的偏离度**（把 5.4.0 的 `ruoyi-common`、`ruoyi-system`、`ruoyi-admin` 目录解出来逐文件比对 SparkOne 现状）：

| 上游改动文件（214） | 数量 | 含义 |
|---|---|---|
| SparkOne 对应文件与 5.4.0 **完全一致** | 156 | 上游补丁可直接套用（`git apply` / cherry-pick 级别），无冲突 |
| SparkOne 对应文件**已改动** | 35 | 其中 7 个是 pom（仅改名/写死 `5.4.0`，不算业务冲突），其余 28 个是业务文件或配置，与本清单有关的冲突见第 5 节 |
| 上游**新增**文件 | 23 | SparkOne 没有，不存在冲突 |

**"15 个租户/MyBatis/Satoken 自定义文件"** 经比对，实际是下面这些（以 5.4.0 为准，含新增文件）：

| 模块 | 文件 |
|---|---|
| tenant（7） | `pom.xml`、`handle/PlusTenantLineHandler.java`、`helper/TenantHelper.java`、`META-INF/spring/…AutoConfiguration.imports`、`config/TenantResolveFilterConfig.java`（新增）、`filter/TenantResolveFilter.java`（新增）、`resolver/TenantResolver.java`（新增） |
| mybatis（6） | `pom.xml`、`resources/common-mybatis.yml`、`core/DeptAssignmentResolver.java`（新增）、`handler/JsonbTypeHandler.java`（新增）、测试 `DeptAssignmentResolverTest`、`MybatisPlusConfigPropertiesTest`（新增） |
| satoken（2） | `pom.xml`、`handler/SaTokenExceptionHandler.java` |

上游 5.4.0→5.6.2 **真正撞上这 15 个文件的只有 3 处**：`PlusTenantLineHandler`（S-11）、`TenantHelper`（N-07）、satoken `pom.xml`（D-03，仅多一个依赖，无实质冲突）。其余 mybatis/satoken/tenant 的上游改动落在 SparkOne 没改过的文件上，文本上可直接套用，但语义上和租户隔离、数据权限相关，仍按"中"标注，要求 T2.3 的租户隔离抽查覆盖。

**冲突风险等级**：高 = 改动文件在上面 15 个之内；中 = 文件虽未被 SparkOne 改过，但属于 tenant/mybatis/satoken 模块或与租户、数据权限语义耦合，或 SparkOne 已改写该文件；低 = SparkOne 文件与 5.4.0 一致，且不在敏感模块；无 = 不需要改动或不适用。

## 1. 汇总

### 1.1 上游 271 个提交按类别计数

| 类别 | 提交数 | 说明 |
|---|---|---|
| 安全修复 | 18 | 归并为 13 个清单项（S-01 … S-13，其中 S-13 为可选加固） |
| Bug 修复 | 56 | 归并为 26 个清单项（B-01 … B-26）；多出的提交是同一问题的重复提交，或依附于数据权限重构 / workflow 的 fix |
| 依赖适配 | 32 | 归并为 11 个清单项（D-01 … D-11），细分为 12 个子项（D-12 … D-23），按库分组见第 3 节 |
| 新功能 / 重构 / 优化 | 110 | 不移植，仅计数，分组见第 4 节 |
| 纯版本号 / 发布提交 | 36 | 只改 pom 版本号或发布标记，版本目标由 T2.1–T2.3 处理，不列清单 |
| 回滚 / 相互抵消 | 19 | revert 与被 revert 的提交成对出现，最终状态为零 |
| **合计** | **271** | |

> 分类以"该提交的实际意图"为准，一个提交只归一类；同一问题的多次提交（如 `a703cb2ad`/`a918b880d`）在清单里合成一行。完整提交→类别映射可用文末附录的命令复现。

### 1.2 清单项按建议统计（共 50 项 = 13 安全 + 26 Bug + 11 依赖；新功能 / 重构另见第 4 节）

| 建议 | 安全 | Bug | 依赖 | 合计 |
|---|---|---|---|---|
| 移植（建议在 T2.8 内做） | 11 | 16 | 0 | 27 |
| 随对应依赖任务移植（T2.1 / T2.2 / T2.3 / T2.4 / T2.5） | 0 | 0 | 10 | 10 |
| 可选（低优先级，视回归情况） | 1 | 4 | 1 | 6 |
| 暂缓（需先做决策） | 0 | 2 | 0 | 2 |
| 不移植（SparkOne 已具备 / 模块不存在 / 依附于不移植的重构） | 1 | 4 | 0 | 5 |
| **合计** | **13** | **26** | **11** | **50** |

（"移植"里的 S-10、B-20 需要先核对 SparkOne 的菜单 / 部门 ID；B-22 只取其中一个 commit。依赖项 D-08 只需升级后验证、不改代码。）

### 1.3 必须移植的安全修复（Top）

1. **S-01** SQL 注入过滤增强（`SqlUtil` / `DataBaseHelper.findInSet`，5.6.2 发布内容）。建议移植时修正上游的两处缺陷，见表。
2. **S-02** 全局异常处理器不再把异常详情返回前端（信息泄露）。
3. **S-03 / S-04** 接口访问日志与操作日志不再输出 `password` 等敏感参数（SparkOne 目前会把登录密码写进日志）。
4. **S-06** 删除 SSE 的 `send` / `sendAll` 接口（任何已登录用户都能向全站推消息）。
5. **S-08** Sa-Token 本地缓存删除不同步（退出 / 踢人后 token 在 Caffeine 里仍可能被命中）。
6. **S-09** `SensitiveHandler` / `TranslationHandler` 的并发缺陷（脱敏序列化器带可变状态，高并发下可能漏脱敏，造成敏感数据泄露）。
7. **S-10** 租户套餐菜单树过滤掉"租户管理"菜单（租户管理员可把平台级菜单授予自己的套餐，越权）。
8. **S-05 / S-07 / S-12** 日志截断 token、租户列表接口限流、Docker 基础镜像 JDK 升级。

## 2. 清单

> 列说明：**SparkOne 状态** 写在"SparkOne 对应文件"列里（"一致"=与 5.4.0 一字不差，可直接套补丁；"已改"=SparkOne 改过，需手工合并；"不存在"=没有对应物）。**关联任务**：T2.1 Boot / T2.2 覆盖版本与 BouncyCastle / T2.3 平台类库 / T2.4 ip2region / T2.5 SnailJob / T2.7 fastjson / T1.5 接口加密 / T1.6 actuator。

### 2.1 安全修复

| 编号 | 类别 | 上游 commit(s) | 上游文件 | SparkOne 对应文件 | 摘要 | 是否移植（建议） | 冲突风险 | 关联任务 |
|---|---|---|---|---|---|---|---|---|
| S-01 | 安全修复 | `8136a0191`（5.6.2 发布提交） | `common-core/…/utils/sql/SqlUtil.java`；`common-mybatis/…/helper/DataBaseHelper.java` | `sparkone-common-core` `SqlUtil`（一致）；`sparkone-common-mybatis` `DataBaseHelper`（一致） | `SQL_REGEX` 增加 `%0A`、`information_schema`，含单引号直接拒绝，改抛 `UtilException`；`findInSet` 对两个入参调用 `SqlUtil.filterKeyword`。**上游缺陷（移植时修掉）**：①关键字先剥掉全部空白再匹配，而 `and `、`exec `、`select ` 等关键字末尾带空格，剥空白后永远匹配不到；②匹配由 `indexOfIgnoreCase` 改成区分大小写的 `indexOf`，`SLEEP(`、`UPDATEXML(` 可以绕过。建议：保留"拒绝单引号"和 `findInSet` 过滤，匹配改成忽略大小写，关键字匹配改在"折叠为单个空格"的字符串上做 | **已移植** `3695399`（D-13；修正上游两个缺陷）。原建议：移植（带修正） | 中（`DataBaseHelper` 属 mybatis 模块，文件本身未被改；`SqlUtil` 公共，改动面大，需回归全部列表查询的排序参数） | T2.8 |
| S-02 | 安全修复 | `ddff4ae38`；配套 `287effdc6`/`e672a3bc6`（SpEL 异常）、`1324a1cb1`（`HandlerMethodValidationException`）见 B-14 | `common-web/…/handler/GlobalExceptionHandler.java` | `sparkone-common-web` `GlobalExceptionHandler`（一致） | 未知异常、系统异常、404 不再回传 `e.getMessage()`，改为固定文案（"发生未知异常，请联系管理员"等）。注意：前端或回归用例若依赖具体报错文本，需同步 | **已移植** `f982498`。原建议：移植 | 低 | T2.8 |
| S-03 | 安全修复 | `0c08455b3`、`dfa7d8825`、`8d29091af` | `common-web/…/interceptor/PlusWebInvokeTimeInterceptor.java`；`common-core/…/constant/SystemConstants.java`（新增 `EXCLUDE_PROPERTIES`） | `sparkone-common-web` `PlusWebInvokeTimeInterceptor`（一致）；`sparkone-common-core` `SystemConstants`（一致） | 接口访问日志（`[PLUS]开始请求`）原样打印请求体与参数，登录密码、改密码的旧/新密码会进日志文件。上游改为用 `JsonNode` 递归删除 `password/oldPassword/newPassword/confirmPassword`，`parameterMap` 同样过滤；`8d29091af` 修 `jsonParam` 为空的 NPE | **已移植** `567e03f`。原建议：移植 | 低 | T2.8 |
| S-04 | 安全修复 | `0c08455b3`、`f6993a149` | `common-log/…/aspect/LogAspect.java` | `sparkone-common-log` `LogAspect`（已改：仅 1 行，`LoginHelper.getTenantId()` → `TenantHelper.getTenantId()`） | 操作日志的敏感字段常量迁到 `SystemConstants.EXCLUDE_PROPERTIES`，并支持 `List` 类型参数逐项过滤（原来整个 List 序列化后不过滤，密码照存库） | **已移植** `567e03f`。原建议：移植 | 低（SparkOne 的 1 行改动与上游改动不在同一行，可自动合并） | T2.8 |
| S-05 | 安全修复 | `a2be9bd3d` | `ruoyi-admin/…/listener/UserActionListener.java` | `sparkone-admin` `UserActionListener`（一致） | 登录 / 登出 / 踢出 / 被顶下线的日志只打印 token 末 8 位，避免日志泄露可直接盗用的 token。该文件同时是 Sa-Token 1.44 的必改点（D-03），合并为一次修改 | **已移植** `567e03f`。原建议：移植 | 低 | T2.3、T2.8 |
| S-06 | 安全修复 | `3de036add` | `common-sse/…/controller/SseController.java` | `sparkone-common-sse` `SseController`（一致；两个接口仍在） | 删除 `GET ${sse.path}/send` 与 `/sendAll`：这两个接口没有任何权限校验，任何已登录用户可向任意用户 / 全员推送消息（钓鱼、骚扰）。SparkOne 前端若没有调用，可直接删 | **已移植** `fa05185`（前端无调用，直接删除）。原建议：移植 | 低 | T2.8 |
| S-07 | 安全修复 | `de61899ee` | `ruoyi-admin/…/controller/AuthController.java` | `sparkone-admin` `AuthController`（已改） | 登录页租户列表接口 `/tenant/list` 加 `@RateLimiter(time=60,count=20,limitType=IP)`，防枚举 / 盗刷。SparkOne 现在未限流 | **已移植** `53ff5f9`。原建议：移植 | 中（`AuthController` 已被 SparkOne 改过，加一个注解与 import，手工合并；且涉及租户登录入口） | T2.8 |
| S-08 | 安全修复 | `0d93589d9`（另有 `2ec802f17`，见 D-03） | `common-satoken/…/core/dao/PlusSaTokenDao.java` | `sparkone-common-satoken` `PlusSaTokenDao`（一致） | `delete` / `deleteObject` 只删 Redis，不清本地 Caffeine 缓存：用户退出、被踢后，同一节点上旧 token 仍可能从本地缓存读到会话。上游改为 Redis 删除成功后 `CAFFEINE.invalidate(key)` | **已移植** `120acf6`（退出后 t+0s 即 401）。原建议：移植 | 中（satoken 模块，文件未被 SparkOne 改过；需验证退出 / 踢人后立即失效） | T2.3、T2.8 |
| S-09 | 安全修复 | `337c2f717`、`f77381864`、`f8612eb52` | `common-sensitive/…/handler/SensitiveHandler.java`；`common-translation/…/core/handler/TranslationHandler.java` | `sparkone-common-sensitive` `SensitiveHandler`（一致）；`sparkone-common-translation` `TranslationHandler`（一致） | `createContextual` 把注解参数写到序列化器单例的成员变量上，多线程并发序列化时 `strategy/roleKey/perms` 会串，造成**漏脱敏**（返回明文手机号、身份证等）。上游改为每次 `createContextual` 返回新实例、成员 `final`；`f8612eb52` 让翻译失败时回退原值而不是产出破坏性的 JSON | **已移植** `09963ef`。原建议：移植 | 低 | T2.8 |
| S-10 | 安全修复 | `529f1e5db` | `ruoyi-system/…/controller/system/SysMenuController.java`（`selectMenuTreeByPackage`） | `sparkone-system` `SysMenuController`（一致） | 租户套餐菜单树过滤掉"租户管理"菜单（`menu.getId()==6L`），并在 `packageId<=0`（新增套餐）时不再查套餐菜单。防止租户管理员把平台级菜单分配进自己的套餐。**移植前须核对 SparkOne 的菜单库里 `menu_id=6` 是否仍是租户管理**（SparkOne 新增过 SSO、品牌等租户类菜单，不要误删或漏删） | **待决策**（D-14：先确认 menu_id=6）。原建议：移植（先核对菜单 ID） | 中（租户权限边界；文件本身一致） | T2.8 |
| S-11 | 安全修复 | `eff131a1e` | `common-tenant/…/handle/PlusTenantLineHandler.java` | `sparkone-common-tenant` `PlusTenantLineHandler`（**已改写**：构造时把 `gen_table`、`gen_table_column` 与 `tenant.excludes` 小写后放入不可变 `HashSet`，`ignoreTable` 用 `contains` 做**精确匹配**） | 上游把 `containsAnyIgnoreCase`（子串匹配，表名 `xxx_sys_oss_config_log` 之类也会被当成忽略租户表，造成租户隔离失效）改为 `equalsAnyIgnoreCase`。SparkOne 已用精确匹配实现，语义等价 | **SKIP**（SparkOne 已等效，不动）。原建议：不移植（SparkOne 已改写，等效） | 高（15 个文件之一，但无需动作；保持现状即可） | T2.3 |
| S-12 | 安全修复 | `60b0faa3c`、`4351fc523` | `ruoyi-admin/Dockerfile` | `sparkone-admin` `Dockerfile`（一致，基础镜像 `liberica-openjdk-debian:17.0.11-cds`） | 基础镜像换成 `bellsoft/liberica-openjdk-rocky:17.0.16-cds`，修复旧 JDK 与 Debian 基础层的已知漏洞。T2.8 移植时直接取更新的 17.0.x（不早于 17.0.16）；如 `deploy/` 目录另有镜像定义，一并更新 | **已移植** `42ea4c1`（取 JDK 21 的 rocky 镜像 21.0.13，非上游的 17.0.16；顺带修正 jar 名）。原建议：移植 | 低 | T2.8（可顺带 T5） |
| S-13（可选） | 安全修复（加固） | `d8d138092` | 11 个 `ruoyi-system/…/controller/**` | `sparkone-system` 对应 Controller（多数一致，`SysDeptController`/`SysPostController`/`SysTenantController`/`SysUserController` 已改） | 为新增 / 修改 / 删除类接口批量补 `@RepeatSubmit`（33 处）与 `@Lock4j`（5 处），防重复提交与并发。改动面大且只是加注解，建议放到回归通过后视情况做 | **SKIP**（可选；改动面大，4 个 Controller 已被改过，放到回归通过后再做）。原建议：可选 | 中（4 个 Controller 已被 SparkOne 改过） | T2.8 |

### 2.2 Bug 修复

| 编号 | 类别 | 上游 commit(s) | 上游文件 | SparkOne 对应文件 | 摘要 | 是否移植（建议） | 冲突风险 | 关联任务 |
|---|---|---|---|---|---|---|---|---|
| B-01 | Bug 修复 | `3904d8032` | `common-idempotent/…/aspectj/RepeatSubmitAspect.java` | `sparkone-common-idempotent` `RepeatSubmitAspect`（一致） | `KEY_CACHE`（ThreadLocal）只在返回值是 `R` 时才清理，其他返回类型会泄漏到线程池里的下一个请求，导致下一个请求 `afterReturning` 误删别人的防重 key。改为 `finally` 无条件 `remove`；顺手把 `R.SUCCESS` 换成 `HttpStatus.SUCCESS` | **已移植** `78f0a77`。原建议：移植 | 低 | T2.8 |
| B-02 | Bug 修复 | `3f9919fbe` | `ruoyi-system/…/controller/monitor/CacheController.java` | `sparkone-system` `CacheController`（一致） | Redis 监控接口取了 `RedisConnection` 不归还，连接池逐步被耗尽。加 `finally RedisConnectionUtils.releaseConnection` | **已移植** `dbe3676`。原建议：移植 | 低 | T2.8 |
| B-03 | Bug 修复 | `29d4bb4e5`、`cce95424c`、`3995d9699` | `common-satoken/…/core/service/SaPermissionImpl.java` | `sparkone-common-satoken` `SaPermissionImpl`（一致） | 用户没有菜单 / 角色权限（`null`）时 `new ArrayList<>(null)` 抛 NPE，导致权限校验 500。改为判空后返回空列表 | **已移植** `78f0a77`。原建议：移植 | 中（satoken 模块，文件未改） | T2.3、T2.8 |
| B-04 | Bug 修复 | `1dbce3ab7` | `ruoyi-system/…/service/impl/SysTenantServiceImpl.java`（`checkAccountBalance`） | `sparkone-system` `SysTenantServiceImpl`（**已改**；第 371 行仍是旧写法 `userMapper.selectCount(new LambdaQueryWrapper<>())`） | 校验租户账号余额时统计的是全库用户数而不是该租户用户数（在忽略租户的上下文里会数到别的租户）。改为 `.eq(SysUser::getTenantId, tenantId)` | **已移植** `dbe3676`。原建议：移植（SparkOne 仍存在此缺陷） | 中（租户核心服务，已被改写，手工合并一行） | T2.8 |
| B-05 | Bug 修复 | `dbcd8f58e`、`8905e232e`、`5c634940c` | `common-mybatis/…/handler/MybatisExceptionHandler.java` | `sparkone-common-mybatis` `MybatisExceptionHandler`（一致） | MyBatis 内部（如租户 / 数据权限拦截器里取登录用户）抛出的 `NotLoginException` 被包成 `MyBatisSystemException`，原来返回 500 + 异常文本；改为取根因，识别 `NotLoginException` 返回 401、`CannotFindDataSourceException` 用 `instanceof` 判断。`5c634940c` 提供 `getRootCause/findCause` 工具方法，是前两条的前置 | **已移植** `78f0a77`（兜底文案另改为固定文本）。原建议：移植 | 中（mybatis 模块，文件未改；与登录态相关） | T2.3、T2.8 |
| B-06 | Bug 修复 | `4f1515848` | `common-security/…/config/SecurityConfig.java` | `sparkone-common-security` `SecurityConfig`（**已改**：新增对非 `REQUEST` 分派的 `SaRouter.stop()` 处理，用于 SSE 异步完成阶段） | Sa-Token 校验失败的响应强制 `Content-Type: application/json`（`setAuth` 里和 `setError` 里各设一次），避免被浏览器当文本渲染。注意 T1.6 也会改这个文件的 actuator 鉴权 | **已移植** `78f0a77`。原建议：移植 | 中（SparkOne 已改，且与 T1.6 同文件，需串行合并） | T1.6、T2.8 |
| B-07 | Bug 修复 | `a94e47406`、`40a0e5787`、`b6b1b2de1`、`4b04a4bf0` | `common-json/…/handler/CustomDateDeserializer.java`；`common-web/…/config/ResourcesConfig.java` | `sparkone-common-json` `CustomDateDeserializer`（一致）；`sparkone-common-web` `ResourcesConfig`（一致） | 日期解析：`DateUtil.parse` 在空串 / 非法值时返回 `null`，原代码直接 `.toJdkDate()` 抛 NPE。同时为 Spring MVC 表单参数（`String→Date`）注册全局转换器 | **已移植** `78f0a77`。原建议：移植 | 低 | T2.8 |
| B-08 | Bug 修复 | `f683ef00b` | `common-json/…/config/JacksonConfig.java` | `sparkone-common-json` `JacksonConfig`（一致） | `builder.modules(javaTimeModule)` 会覆盖 Spring Boot 自动发现的 Jackson 模块；改成声明 `Module` Bean 让 Spring 统一注册。**与 T2.2 的 Jackson 2.21.7 升级相关**，升级后若出现日期 / Long 序列化异常先看这里 | **已移植** `78f0a77`（实测 Long / 日期输出不变）。原建议：移植（随 T2.2 一并验证） | 低 | T2.2、T2.8 |
| B-09 | Bug 修复 | `3a11f1865`、`5a43212cc` | `common-core/…/utils/StreamUtils.java` | `sparkone-common-core` `StreamUtils`（一致） | 空集合时返回 `Collections.emptyList()`（不可变），调用方再 `add` 会抛 `UnsupportedOperationException`，改为 `CollUtil.newArrayList()`。**SparkOne 的 `StreamUtils`（与 5.4.0 一致）已不含 `emptyList()`，此 fix 在 5.4.0 里已经具备**。同文件里把 `findFirst` 改返回 `Optional` 的重构会破坏 SparkOne 现有 3 处调用，不取 | **SKIP**（5.4.0 已含）。原建议：不移植（5.4.0 已含） | 无 | T2.8 |
| B-10 | Bug 修复 | `aa277b373`、`f984f08a1`、`7f9e4e14f`（依附 `948eba656`/`d8ed23f22`/`459e9caf1` 的菜单路由校验增强） | `ruoyi-system/…/service/impl/SysMenuServiceImpl.java` | `sparkone-system` `SysMenuServiceImpl`（一致） | 菜单路由唯一性校验的三处逻辑错误：`or()` 没加括号使条件失效、`Long` 用 `!=`/`==` 比较、按钮菜单不应校验路由、顶级判断少一半条件。这三个 fix 依附于"添加菜单路由地址和名称校验规则"这组新功能，**这组新功能 SparkOne 还没有** | **SKIP**（SparkOne 没有路由校验，fix 无落点）。原建议：不移植（SparkOne 没有该校验，fix 无落点）；若以后引入路由校验再整组引入 | 低 | T2.8 |
| B-11 | Bug 修复 | `9571e7170` | `ruoyi-system/…/service/impl/SysOssServiceImpl.java` | `sparkone-system` `SysOssServiceImpl`（**已改**） | 本地文件上传后文件已被删除，再取 `file.length()` 为 0；改为上传前先取长度。依附于 `b421c8d01`（OSS 附件扩展对象 `SysOssExt`，新功能） | **SKIP**（依附 SysOssExt；SparkOne 上传先读 bytes 再上传，无"先删后取长度"问题）。原建议：不移植（SparkOne 无 `SysOssExt`，且该服务已改写）；复核 SparkOne 自己的上传逻辑里有无同样的"先删后取长度"即可 | 中（已改写） | T2.8 |
| B-12 | Bug 修复 | `0cb4b35f5` | `SysOssController`、`SysProfileController`、`SysOssServiceImpl` | 同左，`SysOssController`/`SysProfileController` 一致，`SysOssServiceImpl` 已改 | 上传 `file` 为 `null` 或空文件时：Controller 里原来的判空没覆盖 `MultipartFile.isEmpty()`，头像上传对 `null` 会 NPE。统一在 `upload` 里校验 | **已移植** `dbe3676`。原建议：移植 | 中（`SysOssServiceImpl` 已改，加 4 行） | T2.8 |
| B-13 | Bug 修复 | `ea9379a52`、`5f2c4205a`、`93c886d3e`、`1d8d93eaa` | `common-social/…/me/zhyd/oauth/request/AbstractAuthWeChatEnterpriseRequest.java`、`AuthDingTalkV2Request.java`（上游新增）；`SocialUtils.java`；`SocialLoginConfigProperties.java` | `sparkone-common-social` `SocialUtils`（**已改**：新增租户级 `PlatformAuthConfig` 分支）；`SocialLoginConfigProperties`（一致）；两个 JustAuth 补丁类不存在 | 修 JustAuth 官方代码的企业微信 / 钉钉 bug（钉钉回调地址未 URL 编码、企微 token 响应处理）、微软登录缺少 `tenantId`。**上游补丁类直接 `import com.alibaba.fastjson.JSONObject`**，与 T2.7（SparkOne 要移除自有代码的 fastjson）相悖 | **SKIP**（补丁类会遮蔽 JustAuth 同名类，无真实企微/钉钉账号无法验证；SparkOne 企微走自有 WeComOAuthService，yml 里没有微软登录配置；上线前随 D-08 的 RG-SOC 真实账号验证再议）。原建议：暂缓：T2.7 的 PoC 结论（D-08）出来后，再决定是否引入补丁类（可改写为 Jackson）；微软 `tenantId` 属性可单独移植（SparkOne 如果不用微软登录则不需要） | 中（`SocialUtils` 已改） | T2.7、T2.8 |
| B-14 | Bug 修复 | `1324a1cb1`、`287effdc6`、`e672a3bc6`、`78baf6497` | `common-web/…/handler/GlobalExceptionHandler.java` | 同 S-02（一致） | 补三类异常处理：Spring 6.1+ 的 `HandlerMethodValidationException`（参数校验失败否则落到 500）、SpEL `ExpressionException`、SSE 的 `AsyncRequestTimeoutException`（不应报错）。与 S-02 同一文件，一并做 | **已移植** `f982498`。原建议：移植 | 低 | T2.1、T2.8 |
| B-15 | Bug 修复 | `3d9ed1b92`、`4b47053dc` | `common-sse/…/controller/SseController.java`、`core/SseEmitterManager.java` | `sparkone-common-sse` 两个文件（一致） | SSE 连接：未登录时 `StpUtil.checkLogin()` 抛异常刷屏，改为 `isLogin()` 判断返回 `null`；SSE 超时时间单位错误（应为毫秒）。其余 SSE 心跳 / 重连（`3934e119d`、`aa1f89e25`、`84baac0a4`）属于功能增强，不取 | **已移植** `fa05185`（仅 isLogin 与超时两处）。原建议：移植（仅这两处小修） | 低 | T2.8 |
| B-16 | Bug 修复 | `89d6f6f24` | `common-websocket/…/handler/PlusWebSocketHandler.java`、`utils/WebSocketUtils.java` | `sparkone-common-websocket` 两个文件（一致） | WebSocket 多线程并发发送导致 IO 阻塞 / `IllegalStateException`：会话用 `ConcurrentWebSocketSessionDecorator` 包装（10s 发送超时、64KB 缓冲），去掉 `synchronized` | **SKIP**（可选；WebSocket 默认关闭且业务代码未使用）。原建议：可选（SparkOne 若实际使用 WebSocket 推送则移植） | 低 | T2.8 |
| B-17 | Bug 修复 | `48213bc9c` | `SysProfileController`、`domain/vo/ProfileUserVo.java`（新增） | `sparkone-system` `SysProfileController`（一致）；`ProfileUserVo` 不存在 | 个人中心接口复用了带脱敏注解的 `SysUserVo`，用户看自己的手机号 / 邮箱也是打码的。新增不带脱敏的 `ProfileUserVo` | **已移植** `dbe3676`（ProfileUserVo 补 createTime）。原建议：移植 | 低 | T2.8 |
| B-18 | Bug 修复 | `a703cb2ad`、`a918b880d`、`bd88e27c8`、`2d7195c61` | `common-encrypt/…/core/EncryptorManager.java`、`interceptor/MybatisEncryptInterceptor.java`、`MybatisDecryptInterceptor.java`；`common-core/…/constant/Constants.java`（`ENCRYPT_HEADER="ENC_"`） | `sparkone-common-encrypt` 对应类（`EncryptorManager`、两个拦截器一致；`CryptoFilter` 已改但本组不涉及） | 防止字段被重复加密：密文加 `ENC_` 前缀，解密遇到无前缀值原样返回；并让解密拦截器处理入参。**破坏性变更**：SparkOne 的 `SysTenantSsoConfig`（`@EncryptField`，多租户 SSO 的 AppSecret）已有存量密文，无前缀，升级后会被当作明文直接返回，登录 SSO 会失败。现网 `mybatis-encryptor.enable` 在 application.yml 里为 false，需先确认 prod 实际取值 | **待决策**（D-12：暂缓，不移植）。原建议：暂缓：需决策（是否写一次性迁移脚本给存量密文补 `ENC_` 前缀，或兼容无前缀）。在决策前不移植；`MybatisEncryptInterceptor.plugin` 的写法修正（用 `Plugin.wrap`）可单独取 | 中（encrypt 模块，文件未改） | T1.5、T2.8 |
| B-19 | Bug 修复 | `ac374b36b` | `SysDeptVo.java` | `sparkone-system` `SysDeptVo`（一致） | `children` 类型由 `List<SysDept>` 改为 `List<SysDeptVo>`，否则树节点上的翻译 / 脱敏注解不生效 | **已移植** `dbe3676`。原建议：移植 | 低 | T2.8 |
| B-20 | Bug 修复 | `7471fa7ee`、`8f95374ce` | `SysDeptController.java`、`SystemConstants.java`（`DEFAULT_DEPT_ID=100`） | `sparkone-system` `SysDeptController`（**已改**） | 禁止删除根部门 / 默认部门，防止删掉后全站部门树断裂。SparkOne 的 `SysDeptController` 已改过，需核对 SparkOne 的默认部门 ID 是否仍是 100 | **已移植** `dbe3676`（默认部门 ID 100 已核对：基线种子数据中根部门为 100）。原建议：移植（核对部门 ID） | 中（已改） | T2.8 |
| B-21 | Bug 修复 | `e24e2c51e`、`0f0a3a181` | `PasswordAuthStrategy.java`、`SysRegisterService.java` | `sparkone-admin` 两个文件（一致） | 验证码比较 `code.equalsIgnoreCase(captcha)`，`code` 为 `null` 时 NPE，改为 `StringUtils.equalsIgnoreCase`。注意 `PasswordAuthStrategy` 在 T2.x 其他任务里可能也会被改 | **已移植** `71f3292`。原建议：移植 | 低 | T2.8 |
| B-22 | Bug 修复 | `3623fc33d`、`341fc144a`、`b0b4e573f`、`14df8e0d9`（PostgreSQL / Oracle 兼容） | `SysUserServiceImpl.java`（`notIn` 参数类型）、`SysDeptMapper.java`/`SysMenuMapper.java`（自定义 SQL）、`DataBaseHelper.java` | `sparkone-system` 对应文件（`SysUserServiceImpl` 一致，两个 Mapper 一致；SparkOne 的 Mapper 仍是 XML 实现） | SparkOne 用的是 PostgreSQL。`3623fc33d`：`excludeUserIds` 以字符串列表传给 `notIn(userId …)`，PG 类型不匹配报错，改为转 `Long`——**适用**。`341fc144a`/`b0b4e573f` 针对上游重构后的 Java 版 Mapper，SparkOne 仍是 XML，**不适用**。`14df8e0d9` 是代码生成模块，不适用 | **SKIP**（SparkOne 的 excludeUserIds 已经 `Convert::toLong`，无需改）。原建议：移植 `3623fc33d`；其余不适用 | 低 | T2.8 |
| B-23 | Bug 修复 | `1feb2a386` | `SysMenuMapper.java`、`SysDeptMapper.java` | `sparkone-system` 对应 XML：`SysMenuMapper.xml`、`SysDeptMapper.xml` | 菜单 / 部门按角色查询时未过滤停用角色。SparkOne 5.4.0 的 XML 里：权限判定路径 `selectMenuPermsByUserId` **已经过滤** `r.status='0'`；`selectMenuListByUserId`、`selectMenuListByRoleId`、`selectDeptListByRoleId` 没有过滤，影响的是菜单树展示与角色编辑回显，接口权限仍由 perms 拦截。上游补丁是对 Java 版 Mapper 写的，不能直接套 | **SKIP**（可选；涉及数据权限展示语义，不在本批做）。原建议：可选：评估后在 XML 里单点补 `status` 条件，不跟随上游的 Mapper 重构 | 中（数据权限相关） | T2.8 |
| B-24 | Bug 修复 | `acab0637b`、`631b6be33`、`0dd3b8dc5`、`39b19ac36`、`314909a53`、`1ad0d5387`、`d0f4d9361`、`603fb7b92` | `common-excel/…` 多个文件 | `sparkone-common-excel` 对应文件（一致） | Excel：大数字转换器导入失败、下拉数据超过 255 字符报错、合并单元格在多 sheet / 末尾空白行 / 未注解字段时错位、批注与必填下标错位、样式覆盖。`603fb7b92` 是 fastexcel 1.3.0 的全局转换器注册写法变化，归入 D-10。若 SparkOne 业务导出不使用合并单元格，只需取 `acab0637b`、`631b6be33` | **SKIP**（可选；33 个业务文件在用 Excel，上游改动需随 fastexcel 回归整体验证）。原建议：可选（取决于 SparkOne 的 Excel 使用面），`603fb7b92` 随 fastexcel 升级 | 低 | T2.3、T2.8 |
| B-25 | Bug 修复 | `581203ba1`、`2e3a42c66` | `common-oss/…/core/OssClient.java` | `sparkone-common-oss` `OssClient`（**已改**：增加私有上传 `uploadPrivate`、15 分钟读写超时） | S3 异步 Netty 客户端并发参数（`connectionAcquisitionTimeout`、`maxConcurrency=100`、`maxPendingConnectionAcquires=1000`）与上传订阅超时 30s→120s。大并发上传时避免"获取连接超时"。其余 `OssClient` 重写（预签名 URL、发布订阅式下载）属于功能 | **SKIP**（可选；OssClient 已被 SparkOne 改写，未遇到并发获取连接超时）。原建议：可选 | 中（已改） | T2.8 |
| B-26 | Bug 修复 | `9bf8ae558`、`2e50e3077`、`8281b838b`、`c88367939`、`9df0a8de1` | `SysUserServiceImpl`、`SysDictDataServiceImpl`、`SpringDocConfig`、`SaPermissionImpl`、`CompleteTaskDTO` | 见各行 | 零散小修：`9bf8ae558`、`2e50e3077`（字典数据按 `dictCode` 二次排序）依附于上游重构；`8281b838b` 是 `SpringDocConfig` 在 `components==null` 时 NPE（并入 D-09）；`c88367939` 是 `PermissionService` 无实现类也能启动；`9df0a8de1` 是 workflow DTO | **SKIP**（依附重构 / 模块不存在）。原建议：不移植（依附重构 / 模块不存在）；`8281b838b` 见 D-09 | 低 | — |

### 2.3 依赖适配

> 这一节的明细按库整理在第 3 节；这里给出汇总行，编号与第 3 节一一对应。

| 编号 | 类别 | 上游 commit(s) | 上游文件 | SparkOne 对应文件 | 摘要 | 是否移植（建议） | 冲突风险 | 关联任务 |
|---|---|---|---|---|---|---|---|---|
| D-01 | 依赖适配 | `89f9617cc`、`f47bd3964`、`65061f17f`、`2fe4c9670` | `ApiDecryptAutoConfiguration`、`FilterConfig`、`AsyncConfig`、`ThreadPoolConfig`、`Threads`、`application.yml` | 对应文件（一致；`ThreadPoolConfig` 引用 `Threads`） | Spring Boot 3.5：`FilterRegistrationBean` → `@FilterRegistration`；线程池改用 `spring.task.execution.mode=force` 并删除自建 `AsyncConfig`/`ThreadPoolConfig`/`Threads`/`ThreadPoolProperties` | 可选（旧写法在 3.5 仍可用，不阻塞升级） | 低 | T2.1 |
| D-02 | 依赖适配 | `2d116146c`（`e669fa321`/`34c3b8119` 是版本号来回） | `common-web/…/config/UndertowConfig.java`、`application.yml` | `sparkone-common-web` `UndertowConfig`（已改，仅 `DefaultByteBufferPool` 缓冲区 16384）；`application.yml`（`max-http-post-size: -1`） | Boot 3.5.10+ 之后 Undertow 大文件上传卡住：需要显式 `UndertowOptions.MULTIPART_MAX_ENTITY_SIZE`，并把 `max-http-post-size` 从 `-1` 改成具体值（上游 `1GB`）。SparkOne 目标是 3.5.16，**必须做** | 随 T2.1 移植 | 低 | T2.1 |
| D-03 | 依赖适配 | `c15701280`、`2ec802f17`、`076a0a44f`、`b48fc5415`、`6b3ed18c3`（Sa-Token 1.44/1.45 与 Boot 3.5 下 satoken 模块缺 `spring-webmvc`） | `UserActionListener`、`PlusSaTokenDao`、`LoginHelper`、`common-satoken/pom.xml` | 对应文件（一致；satoken `pom.xml` 属 15 个自定义文件之一） | Sa-Token 1.44/1.45，详见第 3.1 节 | 随 T2.3 移植 | 高（satoken `pom.xml`，仅追加依赖）/ 中（其余文件） | T2.1、T2.3 |
| D-04 | 依赖适配 | `3965e47d8`、`cd0ee3f01`、`8b97e7bc5`、`f07c20afa`、`5fb289016`、`1165c8dc0`、`1c2b7d701`、`961bca462`、`6c8d637bd`、`af4c38e43`、`6d2f104a4` | `RegionUtils.java`、`AddressUtils.java`、`ip2region.xdb→ip2region_v4.xdb` | 对应文件（一致）；SparkOne `ip2region.xdb` 与 5.4.0 的 blob 相同 | ip2region 3.x，详见第 3.2 节 | 随 T2.4 移植 | 低 | T2.4 |
| D-05 | 依赖适配 | `6c33fa48e`；pom 提交 `3f62a76cc`、`b97f711eb`、`26e10293f`、`cb00f4c9c`、`91f7fab61` | `application-dev.yml`、`application-prod.yml` | 同名文件（已改，SparkOne 里是 `rpc-type: grpc`） | SnailJob 1.10，详见第 3.3 节 | 随 T2.5 移植 | 中（SparkOne 的 yml 已改写） | T2.5 |
| D-06 | 依赖适配 | `d259cac6a`、`041e22605`、`6a2c74537`、`a545f7fc4`、`cb8fa6ff9` | `RedisConfig.java`、`RedisUtils.java`、`QueueUtils.java`、`common-redis/pom.xml` | 对应文件（一致） | Redisson 3.52 与 Netty，详见第 3.4 节 | 随 T2.3 移植 | 低 | T2.3 |
| D-07 | 依赖适配 | `867a5d084` 及 pom | `common-encrypt/pom.xml`、根 pom `bcprov-jdk15to18 → bcpkix-jdk18on` | `sparkone-common-encrypt` `pom.xml`、根 pom（`bcprov-jdk15to18`） | BouncyCastle 换 artifact，详见第 3.5 节 | 随 T2.2 | 低 | T2.2 |
| D-08 | 依赖适配 | `237e78e80` | `CaptchaController`、`CaptchaType`、`UnsignedMathGenerator`（删除） | `sparkone-admin` `CaptchaController`、`sparkone-common-web` `UnsignedMathGenerator`、`CaptchaType`（一致） | Hutool 5.8.40+ 自带"数学验证码不出负数"，上游删除自建 `UnsignedMathGenerator`。SparkOne 不必删除，保留也能编译；仅在升级后验证验证码出题 | 随 T2.3 验证，无需改代码 | 低 | T2.3 |
| D-09 | 依赖适配 | `1452ae968`、`d89e09b94`、`c9774e78c`、`8281b838b` | `SpringDocConfig`、`OpenApiHandler`、`SaToken*Resolver`（新增）、`application.yml`（去掉 `springdoc.components.security-schemes`） | 对应文件（一致） | springdoc 2.8.17：见第 3.6 节。`8281b838b` 的 NPE 保护需要取，权限码展示（nextdoc4j）是新功能，不取 | 随 T2.3 移植 NPE 保护 | 低 | T2.3 |
| D-10 | 依赖适配 | `603fb7b92`、`c01ed3460` | `ExcelBigNumberConvert.java` | `sparkone-common-excel` `ExcelBigNumberConvert`（一致） | fastexcel 1.3.0（原 `cn.idev.excel`，社区称 fesod）：全局转换器要用特殊写法才生效，详见第 3.7 节 | 随 T2.3 移植 | 低 | T2.3 |
| D-11 | 依赖适配 | `48ea66cb1` | 根 `pom.xml`（`maven-compiler-plugin` 用 `<release>`） | 根 `pom.xml`（已改） | 编译参数从 `source/target` 改 `release`，配合 maven-compiler-plugin 3.14.0 | 随 T2.1 | 低 | T2.1 |

> 说明：D-01 … D-11 是按"库 / 主题"归并的 11 个清单项；第 3 节的分库明细 D-12 … D-23 是它们的细分子项（精确到文件和改法），不重复计数。

## 3. 依赖适配：按库分组（供 T2.3–T2.5 直接使用）

> 目标版本以计划附录 A 为准。上游 5.6.2 自己用的是 Spring Boot **3.5.15**（计划是 3.5.16，比上游新一个补丁版），MyBatis 3.5.19、MyBatis-Plus 3.5.16、Sa-Token 1.45.0、Redisson 3.52.0、SnailJob 1.10.0、ip2region 3.3.7、Hutool 5.8.43、springdoc 2.8.17、Boot Admin 3.5.8、lombok 1.18.44、mapstruct-plus 1.5.0、fastexcel 1.3.0、anyline 8.7.3-20260319、sms4j 3.3.5、BouncyCastle 1.83、Warm-Flow 1.8.5。

### 3.1 Sa-Token 1.42.0 → 1.45.0（T2.3）

| 子项 | 上游 commit | 要改的 SparkOne 文件 | 改什么 |
|---|---|---|---|
| D-12 **必改（编译会失败）** | `c15701280` | `sparkone-admin/…/listener/UserActionListener.java` 第 161 行 | `SaTokenListener.doRenewTimeout` 的签名在 1.44 变了：`(String tokenValue, Object loginId, long timeout)` → `(String loginType, Object loginId, String tokenValue, long timeout)`。SparkOne 现状是旧签名，升级后会因 `@Override` 编译失败 |
| D-13 | `2ec802f17` | `sparkone-common-satoken/…/core/dao/PlusSaTokenDao.java` | 1.44 起 `update`/`updateObject` 语义变化，原来"已存在则 `setCacheObject(key,value,true)` 保留 TTL"的分支会导致已存在数据的 TTL 无法更新。上游改成统一 `RedisUtils.setCacheObject(key, value, Duration.ofSeconds(timeout))` |
| D-14 | `076a0a44f` | `sparkone-common-satoken/…/utils/LoginHelper.java` | `isLogin()` 由 `getLoginUser() != null` 改为 `StpUtil.checkLogin(); return true`，避免读取会话对象的开销与 NPE |
| D-15 | `b48fc5415` | `sparkone-common-satoken/pom.xml` | 追加 `org.springframework:spring-webmvc`（Boot 3.5 后 satoken 模块不再传递引入）。此 pom 是 SparkOne 15 个自定义文件之一（改名与写死 `5.4.0`），仅追加一个 `<dependency>` 块，无实质冲突 |
| 配套安全项 | `0d93589d9`、`a2be9bd3d` | 见 S-08、S-05 | 本地缓存失效、token 截断，建议与 D-12/D-13 同一次提交 |
| 未涉及 | `b2d694b90`、`297e92017` | — | 上游试过"异步调用手动传递 Sa-Token 上下文"，随后回滚，**不要移植** |

### 3.2 ip2region 2.7.0 → 3.3.7（T2.4）

| 子项 | 上游 commit | 要改的 SparkOne 文件 | 改什么 |
|---|---|---|---|
| D-16 | `5fb289016`、`f07c20afa`、`8b97e7bc5`、`961bca462`、`1c2b7d701`、`6c8d637bd`、`3965e47d8` | `sparkone-common-core/…/utils/ip/RegionUtils.java` | 整体重写：不再用 `org.lionsoul.ip2region.xdb.Searcher`，改为 `org.lionsoul.ip2region.service.Ip2Region` + `Config.custom().setCachePolicy(Config.BufferCache).setXdbInputStream(...).asV4()`；可选 IPv6 库（`ip2region_v6.xdb`，没有就仅 IPv4）；入口方法 `getCityInfo(String)` 改名 `getRegion(String)`，新增 `getRegion(byte[])` 与 `close()`。常量 `IP_XDB_FILENAME` 改为 `DEFAULT_IPV4_XDB_PATH="ip2region_v4.xdb"` |
| D-17 | `cd0ee3f01`、`6d2f104a4` | `sparkone-common-core/…/utils/ip/AddressUtils.java` | 常量 `UNKNOWN` → `UNKNOWN_IP`，新增 `LOCAL_ADDRESS="内网IP"`；调用改为 `RegionUtils.getRegion(ip)`；IPv4 / IPv6 分别判断内网。**SparkOne 内没有其他地方引用 `AddressUtils.UNKNOWN` 或 `RegionUtils`**（已 grep 全部 `sparkone-*`），影响面仅这两个类 |
| D-18 | `af4c38e43`、`3965e47d8` | `sparkone-admin/src/main/resources/ip2region.xdb` → `ip2region_v4.xdb` | **数据文件格式不兼容，必须换**：实测 SparkOne 当前文件头是版本 `0x0002`（2.0 结构，11,070,083 字节），上游 `ip2region_v4.xdb` 头是版本 `0x0003` 且多了 `ipVersion=4`、`runtimePtrBytes=4` 两个字段（10,641,893 字节）。3.x 的 `asV4()` 按新头解析，旧文件很可能加载失败。做法：从上游 `v5.6.2` 取 `ruoyi-admin/src/main/resources/ip2region_v4.xdb` 放入 `sparkone-admin`，删旧文件（T2.4 验收里用一个内网 IP 和一个公网 IP 验证） |
| 行为差异 | `cd0ee3f01` | 登录日志地区文本 | 3.x 返回形如 `中国|0|广东省|深圳市|电信`，上游 `getRegion` 把所有 `0` 字符替换成"未知"（注意：这会连同别的 `0` 一起替换，是上游的粗糙写法）。旧版结果是去掉 `0|` 的短文本。登录日志展示和历史数据格式会不同，T2.4 决定是否在 `AddressUtils` 里再整形 |

### 3.3 SnailJob 1.5.0 → 1.10.0（T2.5）

| 子项 | 上游 commit | 要改的 SparkOne 文件 | 改什么 |
|---|---|---|---|
| D-19 | `6c33fa48e` | `sparkone-admin/src/main/resources/application-dev.yml`（第 32–33 行）、`application-prod.yml`（第 35–36 行） | 删除 `snail-job.rpc-type: grpc`。上游自 1.7.0 起取消该配置项（只用 netty），保留会因未知属性被忽略或在 1.10 里冲突，且计划里"gRPC 相关高危漏洞随之清零"也依赖不再引入 grpc |
| D-20 | 5.4.0→5.6.2 内 `ruoyi-common-job` 无代码改动 | `sparkone-common-job/…/config/SnailJobConfig.java` | **上游没有改这个模块的任何 Java 代码**（`SnailLogbackAppender`、`SnailClientStartingEvent`、`@EnableSnailJob` 在 1.10 里依旧存在，上游 5.6.2 就是这样编译通过的）。SparkOne 的 `SnailJobConfig` 与上游一致。所以 T2.5 只需：升 `snailjob.version`、删 `rpc-type`、编译 |
| 提醒 | `8d51adee1` | 版本选择 | 上游曾在 1.8.1 遇到"严重依赖冲突"并回滚到 1.8.0，后来 1.9.0/1.10.0 正常。升级后用 `dependency:tree` 检查 Netty / protobuf 是否出现多版本 |
| 提醒 | `be2e5059f` | 启动参数 | 去掉了 Dockerfile / 脚本里 snailjob 的 JVM 参数限制，非必需 |
| 人工事项 | — | SnailJob 服务端 | 计划已要求：启用服务端时需同步升到 1.10.0（写进风险登记） |

### 3.4 Redisson 3.45.1 → 3.52.0 与 Netty（T2.3 / T2.2）

| 子项 | 上游 commit | 要改的 SparkOne 文件 | 改什么 |
|---|---|---|---|
| D-21 **必改（运行时卡死）** | `d259cac6a` | `sparkone-common-redis/…/config/RedisConfig.java` | 注释掉 `if (SpringUtils.isVirtual()) config.setNettyExecutor(new VirtualThreadTaskExecutor("redisson-"))`。Netty 对虚拟线程适配有问题，长时间运行后 Redisson 卡死。SparkOne 若未开启虚拟线程（`spring.threads.virtual.enabled`）则无影响，开启则必须去掉 |
| D-22 | `a545f7fc4` | `sparkone-common-redis/…/utils/RedisUtils.java` | `setCacheObject(key,value,Duration)` 由 `RBatch` 的 `setAsync + expireAsync`（两步，非原子，网络抖动时可能留下永不过期的 key）改为 `RBucket.set(value, duration)` 原子操作；`setCacheObject(key,value,true)` 保留 TTL 的分支同理 |
| 弃用提示 | `cb8fa6ff9` | `QueueUtils.java` | Redisson 新版本标记删除队列功能，上游给 `QueueUtils` 加 `@Deprecated`；若 SparkOne 业务使用了 `QueueUtils`，3.52 编译可能出现弃用告警或后续版本不可用，建议改用 MQ |
| 无需改动 | `041e22605` | `RedisConfig` 里 `FuryCodec` 注释 | 仅把 Fury 更名为 Fory 的注释与 `common-redis/pom.xml` 里的 `fory-core 0.13.1` 依赖（SparkOne 当前是注释状态的 Fury，未启用，不需要引入） |
| Netty 版本 | — | 根 pom | 计划 T2.2 已要求覆盖 `netty.version=4.1.137.Final`；上游未覆盖，由 Boot 托管 |

### 3.5 BouncyCastle（T2.2）

| 子项 | 上游 commit | 要改的 SparkOne 文件 | 改什么 |
|---|---|---|---|
| D-23 | `867a5d084` | 根 `pom.xml` 第 298–300 行；`sparkone-common-encrypt/pom.xml` 第 27 行 | artifact 由 `bcprov-jdk15to18` 改为 **`bcpkix-jdk18on`**（它传递引入同版本 `bcprov-jdk18on`、`bcutil-jdk18on`）。上游用 1.83，但计划要求 ≥1.85，T2.2 取更高者。`bcprov-jdk15to18` 与 `bcprov-jdk18on` 并存会出现重复类，T2.2 做 `dependency:tree` 确认只留一套；注意 aliyun-sdk-oss 带进来的 1.79 需要显式排除或管理（计划已写） |

### 3.6 springdoc 2.8.8 → 2.8.17 与 Spring Boot Admin 3.5.8（T2.3）

| 子项 | 上游 commit | 要改的 SparkOne 文件 | 改什么 |
|---|---|---|---|
| 已并入 D-09 | `8281b838b` | `sparkone-common-doc/…/config/SpringDocConfig.java` | `properties.getComponents()` 为空时跳过 `openApi.components(...)`，避免 NPE。上游把 `security-schemes` 配置从 `application.yml` 去掉（改由 Sa-Token 元数据解析器提供），如果 SparkOne **保留**该 yml 配置则不需要这个改动，但加上判空保护无害 |
| 已并入 D-09 | `0719e53f0` | — | Spring Boot Admin 3.5.5 修复"登录白屏"，SparkOne 若使用 Admin 监控页，升到 3.5.8 即带上，无代码改动 |
| 不取 | `1452ae968`、`d89e09b94`、`c9774e78c` | `SaToken*Resolver`、`OpenApiHandler` | 接口文档展示 Sa-Token 权限码，是新功能 |

### 3.7 fastexcel 1.2.0 → 1.3.0（T2.3）

| 子项 | 上游 commit | 要改的 SparkOne 文件 | 改什么 |
|---|---|---|---|
| D-10（见上表） | `603fb7b92` | `sparkone-common-excel/…/convert/ExcelBigNumberConvert.java` | 1.3.0 里全局 `Converter` 通过 `@ExcelProperty(converter=...)` 之外的方式注册会不生效（参考 fesod issue #648），上游改成"特殊写法"，具体改动在这个类里。这类坑只有升级后跑一次导入导出才能发现，T2.3 的冒烟必须包含"带 Long 大数的 Excel 导入导出" |

### 3.8 其他库（无需改 Java 代码）

| 库 | 目标版本 | 结论 |
|---|---|---|
| MyBatis-Plus 3.5.12 → 3.5.16、MyBatis 3.5.16 → 3.5.19 | 3.5.16 / 3.5.19 | 上游在这两个版本之间**没有改 `common-mybatis` / `common-tenant` 的适配代码**（相关提交 `348d7fc53`、`fc6f61bc9` 只改 pom）。风险在 SparkOne 自己的租户 / 数据权限 SQL 改写上：升级后必须做计划里的"两租户抽查"。上游在 `5.6.2` 还把 `DataBaseHelper` 加了数据库类型缓存（见 S-01 同文件） |
| Hutool 5.8.35 → 5.8.43 | 5.8.43 | 无代码适配；见 D-08（验证码）。≥5.8.40 修复了远程代码执行漏洞，计划已强调 |
| mapstruct-plus 1.4.8 → 1.5.0、lombok 1.18.36 → 1.18.44 | — | 上游无代码适配；SparkOne 若有自己的 `@AutoMapper` 与 lombok 注解处理器顺序（`mapstruct-plus.lombok.version`），升级后编译确认 |
| sms4j 3.3.4 → 3.3.5、anyline 8.7.2 → 8.7.3 | — | 上游无代码适配（anyline 仅用于代码生成） |
| Warm-Flow 1.7.3 → 1.8.9 | — | SparkOne **没有 workflow 模块，也没有任何 Java 代码引用 Warm-Flow**（仅根 pom 的 `dependencyManagement` 与 `application*.yml` 里有 `warm-flow` 配置段）。T2.3 只改版本号即可，或者直接删除这几处死配置；上游相关的 `chart-status-color`、`top-text-show` 配置变化不用跟 |

## 4. 不移植的新功能 / 重构（仅计数）

共 **110 个提交**，分组如下（不逐项列清单）：

| 分组 | 约数 | 代表提交 | 不移植原因 |
|---|---|---|---|
| 数据权限重构（`DataPermissionAdvice/Pointcut/PointcutAdvisor` 取代 `DataPermissionAspect` 与启动期 mapper 扫描缓存；`SysRole/Dept/Menu/Post/User` 的 Mapper 由 XML 改 Java 默认方法；角色数据权限批量校验） | 约 22 | `64c37aaec`、`58b1bf5c3`、`60aca2eef`、`554152635`、`d4a8c25ea`、`a7cddc8d4`、`f3c4c02d7`、`3002585e6`、`c9098563c`、`7147f81b4`、`0ddba506b`、`34bb51f5c` | 大范围重写，SparkOne 的租户 / 数据权限已有自有逻辑；SparkOne 现状下 `@DataPermission` 仍可用（`mapperPackage` 由 `common-mybatis.yml` 配置）。其中的安全点（角色停用过滤）已单列为 B-23，role 数据范围校验在 5.4.0 已有。**不要部分移植**，否则 `PlusDataPermissionInterceptor` 构造函数、`DataPermissionHelper.ignore` 等会不匹配 |
| 工作流相关（SpEL 扩展、流程变量、办理人、任务监听） | 约 22 | `ab3037dc4`、`6fc82a59f`、`2b0dd82d3`、`868bc492a`、`1d4fcf737` 等 | SparkOne 无 workflow 模块 |
| Excel 功能增强（动态下拉、`ExcelWriterWrapper`、分批导出） | 约 8 | `37038449a`、`7bb483813`、`424b2ea16` | 新功能 |
| 验证码样式（`WaveAndCircleCaptcha`，删除 `CaptchaType/Category`） | 约 3 | `6f94095bb`、`2d4685ac5` | 新功能；SparkOne 的 `CaptchaController` / `CaptchaProperties` 仍引用 `CaptchaType`，不要删 |
| SSE / OSS / ID 生成 / 脱敏工具 / 参数配置 / 客户端管理 / 菜单路由校验等功能增强与措辞统一 | 约 55 | `ee0937799`（`IdGeneratorUtil`）、`35a9e4c8e`、`0d87c12d3`（`DesensitizedUtils`）、`d1d47d259`（预签名 URL）、`ad6b3d4b3`（发布订阅下载）、`0418b6c6f`、`35c77403d`、`6036f8750`（同步租户参数）、`0940ba676`、`1a14bdf25`（措辞统一，会改 i18n 与 `CacheNames`） | 新功能、命名重构；`SequenceUtils` 的方法改名（`nextId→getNextId`）、`StreamUtils.findFirst` 改返回 `Optional` 会破坏现有调用，明确不取 |

另有两个"看起来是修复但不能取"的变更要提醒：

- **N-07 `TenantHelper.enableIgnore()/disableIgnore()`、`DataPermissionHelper.enableIgnore()/disableIgnore()` 改为 `private`**（`f70a37c05`）。`TenantHelper` 是 15 个自定义文件之一（SparkOne 加了 `clearDynamicLocal()`），文本合并没问题；但 `sparkone-system` 的 `TenantSsoSyncServiceImpl`（第 120、154 行）**直接调用了 `DataPermissionHelper.enableIgnore()/disableIgnore()`**，一旦改私有就编译失败。结论：**不移植**；若要移植，必须先把该调用改成 `DataPermissionHelper.ignore(Runnable/Supplier)`。
- **N-08 `PlusTenantLineHandler`**：见 S-11，SparkOne 已等效。

## 5. 冲突风险汇总

| 项 | 涉及的 SparkOne 已改文件 | 处置 |
|---|---|---|
| S-11 | `PlusTenantLineHandler`（15 个之一） | 不动，保持 SparkOne 版 |
| N-07 | `TenantHelper`（15 个之一）；`TenantSsoSyncServiceImpl` 调用 | 不移植 |
| D-03 / D-15 | satoken `pom.xml`（15 个之一） | 仅追加 `spring-webmvc` 依赖，手工合并 |
| B-04 | `SysTenantServiceImpl` | 加 `eq(SysUser::getTenantId, tenantId)` 一行 |
| S-07 | `AuthController` | 加 `@RateLimiter` 与两个 import |
| B-06 | `SecurityConfig`（与 T1.6 同文件） | 与 T1.6 串行，先后顺序以 T1.6 先做为宜 |
| B-12 / B-11 | `SysOssServiceImpl`、`OssClient` | 小块手工合并 |
| B-13 | `SocialUtils`、`SocialAuthStrategy` | SparkOne 新增了租户级 SSO 分支；暂缓 |
| B-20 | `SysDeptController` | 核对默认部门 ID |
| S-13 | `SysDeptController`、`SysPostController`、`SysTenantController`、`SysUserController` | 可选项，4 个文件已改 |
| D-02 | `UndertowConfig`（仅缓冲区大小不同） | 低冲突 |
| D-05 | `application-dev.yml`、`application-prod.yml` | 与 T1.3/T1.4（密钥、明文凭据）同文件，注意串行 |

上游在 5.4.0→5.6.2 对 mybatis 模块的改动**没有触及** SparkOne 的 `common-mybatis.yml`、`DeptAssignmentResolver`、`JsonbTypeHandler` 和两个测试类；对 tenant 模块没有触及 `TenantResolveFilterConfig`、`TenantResolveFilter`、`TenantResolver` 与 `AutoConfiguration.imports`。

## 6. 开放问题（需要决策或确认）

1. **B-18 加密头 `ENC_`**：上游为防止重复加密引入了前缀，是破坏性变更。SparkOne 的 `SysTenantSsoConfig` 有 `@EncryptField` 存量密文。需要确认：prod 的 `mybatis-encryptor.enable` 是否为 true；是否接受写迁移脚本补前缀，或让 `decrypt` 兼容无前缀密文。在此之前建议不移植。
2. **S-01 SqlUtil**：是否接受"拒绝含单引号参数"这一行为（可能影响合法的排序字段或搜索词，上游已这样做）；建议同时保留忽略大小写与空白折叠的修正。
3. **S-10 菜单 ID**：SparkOne 的 `sys_menu` 中租户管理是否仍是 `menu_id=6`？需查库或 `script/sql` 初始化脚本。
4. **B-13 JustAuth 补丁类**：依赖 D-08（fastjson 处置）。若最终保留 fastjson，可以直接引入；若移除，需用 Jackson 改写。
5. **D-18 ip2region 数据文件**：计划 T2.4 写的是"不兼容就替换"，本清单已确认头版本不同，建议直接替换为上游 `ip2region_v4.xdb`；需确认可否把约 10 MB 二进制放入仓库（旧文件本来就在）。
6. **S-12 Docker 基础镜像**：`deploy/` 目录下是否有独立镜像定义，是否随 T2.8 一起改，还是归 T5.x。
7. **版本口径**：上游 5.6.2 用 Spring Boot 3.5.15，计划写 3.5.16；SparkOne 各子模块 pom 的 `<version>` 写死为 `5.4.0`（`${revision}` 已被替换）。本清单没有改这个，建议 T2.1 一并确认是否继续写死。
8. **回归文案**：S-02 会把多处报错文本变成固定文案，需要确认 T0.5 回归清单（185 条）里有没有按报错文本断言的用例。

## 附录：复现命令

```bash
# 上游（浅克隆即可）
git clone --filter=blob:none https://github.com/dromara/RuoYi-Vue-Plus up && cd up && git fetch --tags
# 范围内非合并提交（271）
git log --no-merges --format='%h|%s' v5.4.0..v5.6.2 -- ruoyi-common ruoyi-modules/ruoyi-system ruoyi-admin pom.xml
# 范围内改动文件（214）
git diff --name-status v5.4.0 v5.6.2 -- ruoyi-common ruoyi-modules/ruoyi-system ruoyi-admin pom.xml
# 取 5.4.0 目录用于和 SparkOne 逐文件比对
git archive v5.4.0 ruoyi-common ruoyi-modules/ruoyi-system ruoyi-admin | tar -x -C ../v540
```

比对规则：把上游路径按 `ruoyi-common-X → sparkone-common-X`、`ruoyi-modules/ruoyi-system → sparkone-modules/sparkone-system`、`ruoyi-admin → sparkone-admin` 映射后，与 `v5.4.0` 对应文件做字节比较（`cmp`），相同记"一致"，不同记"已改"，不存在记"缺失"。ip2region 数据文件头用 `xxd -l 32` 比对。
