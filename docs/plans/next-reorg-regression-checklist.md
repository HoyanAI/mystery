# next-reorg 核心回归用例清单

> 说明：本清单继承自 SparkOne 仓库的升级改造（next-reorg）。考试、学习、知识库问答、语音业务相关的用例已随模块删除；各用例的“结果”列已重置为“未执行”，原仓库的执行结果不适用于本仓库，需在 mystery 上重新回归。

## 0. 阅读说明

### 0.1 无法完全从代码确认的领域（需要人工补充或核对）

| 编号 | 领域 | 不确定点 | 影响哪些用例 |
|---|---|---|---|
| U-01 | 工作流（Warm-Flow） | 根 pom 只在 `dependencyManagement` 里声明了 warm-flow，没有任何业务模块依赖它；`web/src` 里没有工作流页面（只有 `components/Process/flowChart.vue`）；`warm-flow.enabled` 在 `application.yml` 和 `application-dev.yml` 里都是 `false`。**当前是否有业务在使用工作流无法确认**，可能整块可以裁剪 | RG-WF-* |
| U-02 | 接口加密 | 后端 `application.yml` 写 `api-decrypt.enabled: true`，但 `application-dev.yml`、`application-prod.yml` 均覆盖为 `false`；web 和 user-ui 的 `.env.*` 里 `VITE_APP_ENCRYPT = false`。**生产实际是否开启无法确认**（T1.1 要核实环境变量）。若生产为关，RG-ENC 只能在专门的联调环境验证 | RG-ENC-*、RG-AUTH-* |
| U-03 | SSE / WebSocket | 后端 `sse.enabled`、`websocket.enabled` 在主配置和 dev 配置里都是 `false`，前端 `VITE_APP_SSE`、`VITE_APP_WEBSOCKET` 也是 `false`；业务代码里是否有 `SseUtils`/`WebSocketUtils` 的调用方未逐个核对 | RG-PUSH-* |
| U-04 | 定时任务 | `snail-job.enabled` 在 dev 和 prod 配置里都是 `false`，需要 SnailJob 服务端才能验证调度；`TenantSsoSyncJob` 等是否在生产经 SnailJob 触发无法确认 | RG-JOB-* |
| U-05 | 第三方登录 | 企业微信走自研 `WeComOAuthService`，MaxKey 和 TopIAM 走 JustAuth（`application-dev.yml` 配置了 `justauth.type.maxkey/topiam`，prod 的 client-id 为环境变量）。真实企微 / MaxKey / TopIAM 的账号、可信域名、回调地址需要外部环境，代码无法确认哪些租户真正启用；`AuthController` 的 `/auth/binding/{source}` 账号绑定入口也依赖 JustAuth | RG-SOC-* |
| U-06 | 租户切换 | 后端有 `X-Tenant-Code`（域名租户）和 `X-Tenant-Dynamic`（超管动态切换）两个头，前端 UI 上"租户切换"的具体入口没有逐页确认 | RG-TEN-* |
| U-07 | 数据权限 | `@DataPermission` 在 `SysUser/SysRole/SysDept/SysPost` 的 Mapper 上使用；后续新增业务模块是否需要自定义范围规则，由业务模块设计时确定 | RG-DATA-* |
| U-08 | 外部依赖 | 阿里云 OSS、短信和邮件需要真实或测试凭据；无凭据的用例标 BLOCKED（与 T2.6 一致） | RG-FILE、RG-SOC |
| U-09 | OSS 类型 | 除租户级 `sys_oss_config`，还有 `simple-oss.*`（大文件，`SimpleOssController`）。实际使用哪几种以部署配置为准 | RG-FILE-* |
| U-10 | 菜单名称 | 本清单的页面名称按 `web/src/views` 目录和 controller 推断，真实菜单名以 `sys_menu` 数据为准，执行人对照 | 所有 UI 用例 |
| U-11 | Flyway | 阶段 3 尚未实施，RG-DB 用例按 plan 的 T3.x 验收标准推断，实施后需按实际脚本命名和配置更新 | RG-DB-* |
| U-12 | 升级风险列 | "升级风险"是依据组件版本变化做的推断（哪个升级可能影响该功能），并非已复现的问题；个别内部实现未逐个读代码，已在文字中用"可能"措辞 | 全部 |

### 0.2 约定

- **优先级**：P0 = 阻断上线（主链路、安全）；P1 = 重要功能；P2 = 次要 / 边缘功能或需要特殊环境。
- **类型**：API = 用接口工具 / 脚本即可验证；UI = 必须在浏览器页面操作；API+UI = 两者都要。
- **账号约定**：`root-admin` 为超级管理员；`A-admin` / `B-admin` 为租户 A / B 管理员；`A-u1`、`A-u2` 为租户 A 普通用户；`A-limited` 为只有极少权限的账号。具体账号由执行人准备。
- **加解密开关**：除 RG-ENC 外，其余用例默认在"接口加密关闭"环境执行；RG-ENC 通过后，对 P0 登录类用例在"加密开启"下再跑一遍。
- **租户头**：多数租户相关接口通过请求头 `X-Tenant-Code` 解析租户；dev 环境缺省回落到 `root`（见 `TenantResolveFilter`），prod 不回落。
- **结果列**填写：`PASS` / `FAIL`（附缺陷编号）/ `BLOCKED`（附原因）/ `N/A`（附原因）。

用例统计见文末。

---

## 1. 启动与环境基线（BASE）

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-BASE-01 | P0 | API | 空库或已有库；Redis 可用；dev profile | 启动 `sparkone-admin`，观察日志直到 `Started` | 无 `APPLICATION FAILED TO START`、无 BeanCreationException、无 ClassNotFound / NoSuchMethod；多租户、MyBatis-Plus、Redisson、Sa-Token 初始化日志正常 | Boot 3.5、Redisson、MyBatis-Plus、Sa-Token 同时升级，最易在启动期暴露不兼容 | 未执行 |
| RG-BASE-02 | P0 | API | prod profile，按 `env-example.properties` 注入全部环境变量 | 以 prod profile 启动 | 能启动；缺少 `SA_TOKEN_JWT_SECRET` 时启动失败且提示明确（T1.3 实现后） | T1.3 密钥去默认值、启动校验 | 未执行 |
| RG-BASE-03 | P1 | API | 已打包的 jar（`./mvnw -B -DskipTests package -Pprod`） | 检查 `BOOT-INF/lib` 依赖版本 | spring-core 6.2.19、undertow 2.3.24、micrometer 1.15.12、netty 4.1.137、jackson 2.21.7、pgjdbc 42.7.12（见计划附录 A）；无不该并存的重复 jar（如 fastjson 与 fastjson2 并存需符合 D-08） | 版本覆盖项是否生效（T2.1 / T2.2） | 未执行 |
| RG-BASE-04 | P1 | API | 后端已启动 | 访问 `/`（`IndexController`）；dev 访问 springdoc 文档页；prod 访问 `/v3/api-docs` | 首页返回正常；dev 文档页可开；prod 的 api-docs 不可访问（`springdoc.api-docs.enabled=false`） | springdoc 2.8.17 与 Boot 3.5 | 未执行 |
| RG-BASE-05 | P1 | API | 后端已启动 | 检查 Undertow 参数（`REQUEST_PARSE_TIMEOUT`、`NO_REQUEST_TIMEOUT` 均为 600000）与 `multipart.location` 是否生效 | 配置生效，大文件上传不被默认超时截断 | Undertow 2.3.24 与 Boot 3.5 对 server options 的处理 | 未执行 |
| RG-BASE-06 | P2 | API | 后端已启动 | 检查日志级别、`logback-plus.xml` 输出、`./logs/sys-console.log` 是否生成 | 日志按 profile 输出；无 logback 配置警告 | Boot 3.5 的 logging 变化 | 未执行 |

## 2. 配置安全与加固（CFG）

> 对应阶段 1，T1.x 实施后才能执行；未实施的项标 `N/A`。

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-CFG-01 | P0 | API | T1.3 已完成；设置 `SA_TOKEN_JWT_SECRET` 为强随机值 | 启动 → 登录拿到 token → 调用需要登录的接口；换一个密钥重启后用旧 token 再调用 | 登录成功、token 可用；换密钥后旧 token 返回 401 | JWT 密钥默认值 `abcdefghijklmnopqrstuvwxyz` 被移除 | 未执行 |
| RG-CFG-02 | P0 | API | T1.3 已完成 | 分别用"变量未设置 / 长度小于 32 / 等于公开默认值"三种配置启动 | 三种情况均拒绝启动，提示说明原因 | 启动校验是否漏判 | 未执行 |
| RG-CFG-03 | P0 | API | T1.4 已完成；仅按 `env-example.properties` 配置 | 全仓库 `git grep` 数据库地址、公网 IP、`client-secret`、`access-key`、`secret-key` | `application*.yml` 里没有明文凭据（含 `simple-oss.*` 的默认 access-key / secret-key）；本地按 env-example 能启动 | 配置迁移到环境变量后遗漏，或占位符写错导致启动失败 | 未执行 |
| RG-CFG-04 | P0 | API+UI | T1.5 已完成 | 检查后端 `api-decrypt` 密钥来源；检查 `web/.env.*`、`user-ui/.env.*` 与构建产物 | 仓库里搜不到旧 512 位 RSA 密钥；密钥来自环境变量或构建注入 | 前后端密钥必须同时更换 | 未执行 |
| RG-CFG-05 | P1 | API | T1.7 已完成 | 检查 `application-prod.yml` 的 `snail-job.token`、`pom.xml` 各 profile 的 `monitor.password` | token 来自环境变量；无写死密码 | 配置迁移遗漏 | 未执行 |
| RG-CFG-06 | P1 | API | 第三方登录平台的 client-id / secret 已改为环境变量，且部分平台未配置 | 在 dev 和 prod 配置下分别启动，访问 `/auth/sso/authorize?platform=...` | 未配置的平台返回"该平台未启用"，不抛 500，启动不因空值失败 | justauth 的 `type.*` 配置项迁移后空值处理 | 未执行 |

## 3. 账号密码登录与验证码（AUTH）

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-AUTH-01 | P0 | API+UI | 后端、web 已启动；`captcha.enable=true`，类型 MATH | 打开 web 登录页，取验证码（`GET /auth/code`），输入正确计算结果 + 账号密码，登录 | 登录成功，跳转首页，请求头带 `Authorization`，菜单正常加载 | Sa-Token 1.45、验证码存 Redis（Redisson 3.52）、验证码图渲染（Hutool 5.8.43） | 未执行 |
| RG-AUTH-02 | P0 | API+UI | 同上 | 验证码填错、留空、过期后提交各一次 | 返回明确的验证码错误 / 过期提示，不登录；刷新后可重新取码 | Redis 过期策略与序列化 | 未执行 |
| RG-AUTH-03 | P0 | API | 同上 | 用错误密码连续登录超过 `user.password.maxRetryCount`（5 次） | 达到次数后账号被锁定 10 分钟，锁定期内正确密码也不能登录；锁定期过后恢复 | Redis 计数与过期；Sa-Token 异常处理 | 未执行 |
| RG-AUTH-04 | P0 | API | 已登录 | 调用 `POST /auth/logout`，再用旧 token 访问 `GET /system/user/getInfo` | 登出成功；旧 token 返回 401 | Sa-Token token 存储（`TenantSaTokenDao`）与 1.45 的 API 变化 | 未执行 |
| RG-AUTH-05 | P0 | API | 已登录 | 把 `clientid` 请求头改成其他值访问接口；不带 `Authorization` 访问 | 前者返回"客户端ID与Token不匹配"，后者 401；`/auth/login` 等排除路径不受影响 | `SecurityConfig` 拦截逻辑在 Sa-Token / Spring MVC 升级后的行为 | 未执行 |
| RG-AUTH-06 | P1 | API+UI | 登录页展示租户选择 | 打开登录页查看租户列表（`GET /auth/tenant/list`）；选择租户后登录 | 列表按域名 / 配置返回；登录后 token 属于所选租户 | `LoginTenantVo` 序列化（Jackson 2.21） | 未执行 |
| RG-AUTH-07 | P1 | API | 注册开关由 `sys_config` 控制 | 开启注册开关后调用 `/auth/register`，关闭后再调用 | 开启时成功；关闭时提示不允许注册 | 参数校验（Hibernate Validator）行为 | 未执行 |
| RG-AUTH-08 | P1 | API | 账号绑定了手机 / 邮箱，短信 / 邮件可用 | 调用 `GET /resource/sms/code`、`/resource/email/code`，用验证码登录（`SmsAuthStrategy` / `EmailAuthStrategy`） | 验证码发送成功（`mail.enabled=false` 时给出明确提示）；校验后登录成功 | sms4j 3.3.5、mail 配置 | 未执行 |
| RG-AUTH-09 | P1 | UI | 已登录 | 个人中心修改密码；退出后用新密码登录 | 新密码可登录，旧密码不可 | 加密开启时该接口走加密传输（RG-ENC） | 未执行 |
| RG-AUTH-10 | P1 | API+UI | `is-concurrent=true` | 同一账号在两个浏览器登录；在"在线用户"页强退其中一个 | 两个会话并存；被强退的会话 401，另一个不受影响 | Sa-Token 会话管理（`SysUserOnlineController`） | 未执行 |
| RG-AUTH-11 | P2 | UI | web 登录页 | 检查"记住密码"、国际化切换 | 功能正常；国际化文案不是 key | `i18n/messages` 与 Boot 3.5 | 未执行 |
| RG-AUTH-12 | P1 | API+UI | 无 | 分别用内网 IP 与公网 IP（经代理构造 `X-Forwarded-For`）登录各一次，打开"登录日志" | 日志里 IP、归属地、浏览器、操作系统正确；内网显示内网标识 | ip2region 2.7→3.3.7 API 变化（T2.4）、`ip2region.xdb` 文件格式 | 未执行 |

## 4. 第三方登录与 SSO（SOC）

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-SOC-01 | P0 | API+UI | 租户已在 `/system/tenant/sso` 配置企业微信并 `loginEnabled=true` | 登录页点击企业微信（`GET /auth/sso/authorize?platform=wecom`，带 `X-Tenant-Code`） | 返回授权 URL（在 `data` 里，含签名 state）；浏览器跳转到企微授权页 | `SocialLoginController` / `SocialUtils` / JustAuth 1.16.7；`R.ok(msg, data)` 序列化 | 未执行 |
| RG-SOC-02 | P0 | API+UI | 企微授权完成，用户已在系统绑定 | 回调页提交 `POST /auth/sso/callback`（code + state） | 校验通过并签发 token，进入首页；LoginVo 字段完整 | fastjson 1.2.83（JustAuth 依赖）与 T2.7 改造后行为一致；Jackson 2.21 | 未执行 |
| RG-SOC-03 | P0 | API+UI | 企微应用内打开 user-ui `/silent` | 无 token 时 `GET /auth/sso/authorize-url?platform=wecom&redirect=...` → 企微回跳 → `POST /auth/sso/silent-login` | 企微 OAuth2 链接可跳转；`WeComOAuthService.exchangeCode`（调用 `gettoken`、`getuserinfo`）取到 userid；登录成功进入 H5 首页 | T2.7 把 fastjson 换成 Jackson，`AuthUser.rawUserInfo` 的构造方式变化；HTTP 客户端（Hutool）升级 | 未执行 |
| RG-SOC-04 | P0 | API | 构造非法 state、过期 state、其他租户的 state | 提交 `/auth/sso/callback` 与 `/auth/sso/silent-login` | 全部被拒绝（"租户标识不匹配 / state 无效"），不签发 token | `SocialAuthStateHolder` HMAC 签名与时间校验；`sparkone.social.state-secret` 不能用默认值 | 未执行 |
| RG-SOC-05 | P0 | API | 企微用户未在系统绑定 | 完成授权回调 | 返回未绑定 / 未授权，不自动创建账号 | `authenticateBoundUserOrReject` 逻辑 | 未执行 |
| RG-SOC-06 | P1 | API+UI | 租户已配置 MaxKey（`justauth.type.maxkey`） | 登录页点击 MaxKey → 授权 → 回调 | 能走通并登录；`server-url` 与 `redirect-uri` 正确 | JustAuth + fastjson；依赖外部 MaxKey 服务（U-05） | 未执行 |
| RG-SOC-07 | P1 | API+UI | 租户已配置 TopIAM | 同上 | 能走通并登录 | 同上 | 未执行 |
| RG-SOC-08 | P1 | API | 已登录普通账号 | 账号绑定：`GET /auth/binding/{source}` → `POST /auth/social/callback` → `GET /system/social/list` → `DELETE /auth/unlock/{socialId}` | 绑定后列表可见，解绑后消失 | JustAuth 与 `SocialAuthStrategy` | 未执行 |
| RG-SOC-09 | P1 | API+UI | 租户管理员 | `/system/tenant/sso` 新增 / 修改 / 删除配置；触发 `POST /system/tenant/sso/sync`；查看 `GET /system/tenant/sso/sync/logs` | 配置保存后品牌接口的 `ssoPlatforms` 更新；同步后用户 / 部门入库，日志有记录 | 批量写入时租户与数据权限拦截；MyBatis-Plus 3.5.16 | 未执行 |
| RG-SOC-10 | P1 | UI | 登录页 | 租户未启用某平台时检查按钮；调用 `/auth/sso/authorize?platform=未启用平台` | 按钮不展示；接口返回"该平台未启用" | 品牌接口缓存 | 未执行 |
| RG-SOC-11 | P1 | API | `/api/integration/**` 在 `security.excludes` 里 | 用合法与非法 token 分别调用 `/api/integration/token/verify`、`/api/integration/user/info` | 合法返回用户信息；非法明确拒绝；无需 Sa-Token 登录 | 排除路径在 Boot 3.5 路径匹配下是否仍生效 | 未执行 |
| RG-SOC-12 | P2 | API | 平台为钉钉 / 飞书 | `POST /auth/sso/silent-login` | 返回 token 或明确错误 | JustAuth | 未执行 |

## 5. 租户切换、隔离与品牌（TEN）

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-TEN-01 | P0 | API | 租户 A、B 各有用户、角色、部门 | A-admin 登录后查询 `/system/user/list`、`/system/role/list`、`/system/dept/list` | 只看到 A 的数据 | MyBatis-Plus 3.5.16 + JSqlParser 租户拦截器（`PlusTenantLineHandler`）的 SQL 解析 | 未执行 |
| RG-TEN-02 | P0 | API | 已知 B 租户的用户 / 角色 / 部门 ID | A-admin 用 B 的 ID 调 `GET /system/user/{id}`、`PUT /system/user`、`DELETE /system/user/{ids}`、`GET /system/role/{id}` | 返回不存在 / 无权限，且 B 的数据未被修改 | 同上；越权风险 | 未执行 |
| RG-TEN-03 | P0 | API | 同上 | 用 A 的 token 带 `X-Tenant-Code: B 的代码` 访问业务接口 | 被拒绝（租户不匹配），不返回 B 的数据 | `TenantResolveFilter` 与 Sa-Token 租户校验；升级后 Filter 顺序可能变化 | 未执行 |
| RG-TEN-04 | P0 | API | 排除表（`sys_menu`、`sys_tenant`、`sys_tenant_package`、`sys_role_menu`、`sys_client`、`sys_oss_config` 等） | A-admin 查询菜单、角色菜单关联 | 菜单数据正常（排除表不加租户条件），角色 - 菜单关联只对本租户角色有效 | `tenant.excludes` 的表名匹配规则 | 未执行 |
| RG-TEN-05 | P0 | API+UI | 超管 | 通过 `X-Tenant-Dynamic` 动态切换租户后查询业务数据、新增一条数据，再切回 | 查看和写入都落到被切换租户；切回后恢复；缓存没有串租户 | `TenantHelper` 动态租户、Redis 缓存 key 前缀（`TenantKeyPrefixHandler`）、`TenantSpringCacheManager` | 未执行 |
| RG-TEN-06 | P0 | API | A、B 租户均有字典 / 配置缓存 | A 修改字典后，B 查询同一字典类型 | B 不受影响；缓存 key 含租户前缀 | Redisson 3.52 / Spring Cache 序列化 | 未执行 |
| RG-TEN-07 | P1 | API+UI | 租户管理 | 新建租户（含套餐）→ `syncTenantPackage` → `syncTenantDict` → 租户管理员登录 | 新租户可登录，菜单范围等于套餐；字典同步成功 | `SysTenantServiceImpl` 初始化事务，Spring 6.2 事务代理 | 未执行 |
| RG-TEN-08 | P1 | API+UI | 租户已配置域名 / 子域名 | 用 `admin-xxx` 子域名打开登录页，抓取 `GET /tenant/brand`（带 `X-Tenant-Code`） | 返回该租户品牌（名称、logo、主题、`ssoPlatforms`）；登录页显示品牌 | `TenantBrandController` / `TenantBrandService` 缓存；Jackson 序列化 | 未执行 |
| RG-TEN-09 | P1 | API+UI | 不存在的租户 code | 请求 `/tenant/brand`，`X-Tenant-Code: not-exist` | 404 `tenant not found`；前端跳转 `tenant-invalid` 页 | Filter 的 `sendError` 在 Boot 3.5 / Undertow 下的响应 | 未执行 |
| RG-TEN-10 | P1 | API+UI | 租户管理员 | 修改租户品牌名称，30 秒内刷新登录页；登录后调用 `GET /system/tenant/current-brand` | 新品牌生效（缓存已清除） | Redis 缓存失效 | 未执行 |
| RG-TEN-11 | P1 | API | 租户到期、被停用 | 租户过期 / 停用后登录，并用已登录会话访问接口 | 登录被拒；已有会话访问被拒，提示租户不可用 | 租户状态校验在 Sa-Token 1.45 登录流程中的调用点 | 未执行 |
| RG-TEN-12 | P1 | API | 租户配置了账号数量上限 | 创建用户超过上限 | 提示超过上限 | 租户拦截下的 count 查询 | 未执行 |
| RG-TEN-13 | P2 | API | dev profile，无 `X-Tenant-Code` | 不带租户头访问；带 `?tenant=xxx`；prod profile 下重复 | dev 回落到 `sparkone.dev.default-tenant-code`（默认 root）；prod 不回落 | Filter 对 profile 的判断 | 未执行 |

## 6. 菜单与按钮权限（PERM）

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-PERM-01 | P0 | API+UI | A-limited 只有 `system:post:list` + `query` | 登录后看菜单；直接调用无权限接口 `POST /system/post` | 菜单只显示被授权项；无权限接口返回 403，而不是 500 | Sa-Token 1.45 的 `@SaCheckPermission` 处理与异常映射 | 未执行 |
| RG-PERM-02 | P0 | UI | 同上 | 在岗位页检查"新增 / 修改 / 删除"按钮 | 按钮由权限指令控制，无权限不显示 | 前端 pinia / vue-router 升级后的路由守卫和权限指令 | 未执行 |
| RG-PERM-03 | P0 | API+UI | 角色管理 | 修改某角色的菜单权限并保存；该角色用户刷新或重新登录 | 菜单权限即时（或重新登录后）更新；旧 token 不能越权 | 权限缓存（Redis）与 Sa-Token 权限列表 | 未执行 |
| RG-PERM-04 | P0 | API | 超管 / 租户管理员 / 普通角色 | 分别访问 `/system/menu/list`、`/system/role/list`、`/system/tenant/list` | 超管可访问租户管理；租户管理员不能访问租户列表；普通角色按权限 | 角色 key 判断逻辑 | 未执行 |
| RG-PERM-05 | P1 | UI | 登录后 | 在深层路由刷新（F5） | 动态菜单路由重建，不白屏、不 404；`web/src/views/**` 懒加载组件均能加载 | Vite / Vue Router 升级后的动态 `import()` 路径 | 未执行 |
| RG-PERM-06 | P1 | UI | 登录 | 菜单管理新增 / 编辑 / 删除菜单；角色管理分配菜单 | 保存成功，菜单树展示正确 | Element Plus 升级后 Tree、Dialog 表现 | 未执行 |
| RG-PERM-07 | P0 | API | 需登录的接口 | 无 token 访问 `/system/user/list`、`/system/role/list`、`/system/tenant/list` | 全部 401 | `security.excludes` 在路径匹配变化下是否被意外放宽（`/**/*.js`、`/*/api-docs/**` 等） | 未执行 |
| RG-PERM-09 | P2 | UI | 用户管理 | 分配角色（`/system/user/authRole`）、重置密码、启停用户 | 保存成功，状态生效 | 参数校验与字典翻译 | 未执行 |

## 7. 数据权限（DATA）

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-DATA-01 | P0 | API | 角色数据范围分别为 全部 / 自定义 / 本部门 / 本部门及以下 / 仅本人，各自有用户 | 逐个角色登录，查询 `/system/user/list`、`/system/dept/list`、`/system/role/list` | 结果与数据范围一致 | `@DataPermission` + MyBatis-Plus 3.5.16 拦截器 + JSqlParser 的 SQL 改写 | 未执行 |
| RG-DATA-03 | P0 | API | 同上 | 受限用户用 ID 直接查详情、修改、删除超范围记录 | 无权限或不存在，修改 / 删除无效 | 数据权限只作用于列表而不作用于详情的常见回归 | 未执行 |
| RG-DATA-04 | P1 | API | 角色数据范围为"自定义" | 修改自定义部门后重新查询 | 立即按新范围生效；无脏缓存 | Redis 缓存、`DataPermissionHelper` | 未执行 |
| RG-DATA-05 | P1 | API | 多租户 + 数据权限 + 分页同时生效 | 翻页，核对 total 与列表条数 | total 与行数一致，无重复 / 漏项 | 分页 count SQL 在多拦截器下是否被错误改写 | 未执行 |
| RG-DATA-06 | P1 | API | 通讯录同步（`TenantSsoSyncServiceImpl` 带 `@DataPermission`） | 触发同步 | 同步过程不被数据权限误过滤 | 同上 | 未执行 |

## 11. 文件上传与 OSS（FILE）

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-FILE-01 | P0 | API+UI | `sys_oss_config` 已配置可用（U-09） | 在 `views/system/oss` 上传图片、PDF、文档（`POST /resource/oss/upload`）；列表（`/list`、`/listByIds`）；下载（`/download/{id}`）；删除 | 上传返回 URL / ossId；下载内容与原文件一致；删除后列表消失 | Boot 3.5 multipart；S3 / OSS 客户端；Hutool 文件工具 | 未执行 |
| RG-FILE-02 | P0 | UI | 个人中心 | 上传头像 | 头像更新并显示 | 同上 | 未执行 |
| RG-FILE-03 | P0 | API | `simple-oss.*` 已配置；准备约 500MB 与 2GB 文件 | `POST /simple-oss/upload`、`/local-upload`、`/stream-upload` | 大文件上传成功，不 OOM，不被超时中断；返回地址可访问 | Undertow 2.3.24 + `REQUEST_PARSE_TIMEOUT`；multipart 大小配置；T1.4 移除默认 access-key 后需环境变量 | 未执行 |
| RG-FILE-04 | P1 | API | 无 | 上传超过大小限制的文件、非法扩展名的文件 | 返回明确错误（不是 500） | `spring.servlet.multipart` 配置绑定 | 未执行 |
| RG-FILE-05 | P1 | API | 多租户 | A 租户上传后，B 租户查询 `/resource/oss/list` | 不可见 | 租户插件 | 未执行 |
| RG-FILE-06 | P1 | UI | OSS 配置页 | 新增 / 修改 / 切换默认 OSS 配置 | 配置保存成功，切换后新上传走新配置；缓存刷新 | Redis 缓存（`sys_oss_config` 在 tenant excludes 中） | 未执行 |
| RG-FILE-07 | P2 | API | 私有桶 | 获取私有文件签名 URL 并访问 | 有效期内可访问，过期后拒绝 | OSS SDK 版本升级后的签名 | 未执行 |
| RG-FILE-08 | P1 | API | XSS 过滤开启（`xss.enabled=true`） | 提交含 `<script>` 的普通字段；在 `/system/notice`（排除 URL）提交富文本 | 普通字段被过滤；公告富文本保留 | XSS 过滤器注册方式在 Boot 3.5 下的行为 | 未执行 |

## 12. Excel 导入导出（XLS）

> 项目中多处使用 `ExcelUtil`（用户、字典、岗位、租户、日志等）。

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-XLS-01 | P0 | API+UI | 用户管理 | 下载导入模板（`POST /system/user/importTemplate`），填 3 行有效 + 2 行错误数据（重复账号、非法手机号）导入（`/importData`，含"更新已有"开关） | 成功 / 失败条数正确，错误行有原因；成功用户可登录；字典字段（性别、状态）映射正确 | fastexcel 1.2→1.3 监听器、字典转换器；Hutool；参考 `SysUserImportListenerTest` | 未执行 |
| RG-XLS-02 | P0 | API+UI | 用户列表有数据 | 导出用户（`POST /system/user/export`） | 文件可用 Excel / WPS 打开；列头、字典翻译、日期格式符合预期；中文不乱码 | fastexcel 1.3 与 POI 版本；翻译模块 | 未执行 |
| RG-XLS-03 | P1 | API+UI | 各模块有数据 | 导出：字典、岗位、操作日志、登录日志、租户（`/system/tenant/export`）；其中一个模块做大数据量（约 10 万行）导出 | 均能下载且内容与列表一致；大数据量不 OOM | 同上 | 未执行 |
| RG-XLS-05 | P1 | API | 受限数据范围账号 | 用受限账号导出 | 只导出可见数据 | RG-DATA | 未执行 |
| RG-XLS-06 | P2 | API | 异常输入 | 向导入接口上传非 Excel、空文件、超大文件 | 明确错误提示，不 500 | 异常映射 | 未执行 |

## 13. 工作流（WF，warm-flow）

> 见 U-01：当前仓库没有引用 warm-flow 的业务代码或页面，`warm-flow.enabled=false`。建议先由人确认是否有业务使用，再决定保留或裁剪本节。
>
> **2026-10-30 更新**：Warm-Flow 的残留已经在 T7.2（后端）和 T7.3（前端）清理掉了，RG-WF-02、RG-WF-03 作废，只保留 RG-WF-01 作为回归项。

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-WF-01 | P1 | API | Warm-Flow 已移除（T7.2） | 启动应用，访问 `/warm-flow-ui/config` | 应用正常启动；不论是否登录，都返回响应体 `code=404`「请求地址不存在」（框架统一返回 HTTP 200；登录校验只覆盖已注册的接口路径）。T7.2 已实测 | 移除 Warm-Flow 残留（T7.2） | 未执行 |
| ~~RG-WF-02~~ | — | — | 作废（T7.2 已移除工作流） | — | — | — | |
| ~~RG-WF-03~~ | — | — | 作废（T7.3 已删除 `components/Process`） | — | — | — | |

## 14. 接口加解密（ENC）

> 见 U-02：默认前后端都关闭。需在联调环境同时打开：后端 `api-decrypt.enabled=true`，前端 `VITE_APP_ENCRYPT=true`，并使用 T1.5 生成的新密钥对。

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-ENC-01 | P0 | API+UI | 加密开启，新密钥已注入前后端 | web 登录（`/auth/login`）并进入首页 | 请求头带 `encrypt-key`，请求体为密文；服务端解密成功，响应被加密，前端解密后页面正常 | `sparkone-common-encrypt` 的 Filter / Advice 在 Spring 6.2 下的 Request / Response 包装；Hutool 5.8.43 / BouncyCastle ≥ 1.85；T1.5 换密钥 | 未执行 |
| RG-ENC-02 | P0 | UI | 同上 | user-ui 登录、个人中心修改资料 | 同上 | 加密请求体在 user-ui 与 web 两端的一致性 | 未执行 |
| RG-ENC-03 | P0 | API | 同上 | 用旧密钥（或明文）请求加密接口 | 被拒绝（解密失败），不泄露堆栈 | 密钥更换后浏览器缓存的旧前端 js 造成的失败提示 | 未执行 |
| RG-ENC-04 | P1 | API+UI | 同上 | 修改密码、用户新增 / 编辑、文件上传（multipart） | 加密接口正常；上传不被加密破坏 | 注解覆盖范围 | 未执行 |
| RG-ENC-05 | P1 | API | 加密关闭（当前默认） | 不带 `encrypt-key` 调登录和业务接口 | 正常工作 | 关闭状态下 Filter 不应再尝试解密 | 未执行 |
| RG-ENC-06 | P1 | UI | 前端构建 | 检查构建产物与仓库是否含 RSA 私钥常量；`VITE_APP_RSA_PRIVATE_KEY` 是否构建注入 | 仓库无旧私钥；生产构建使用新私钥（响应解密在浏览器端使用私钥的固有风险需在 D-09 记录） | T1.5 / T4.3 | 未执行 |
| RG-ENC-07 | P2 | API | `mybatis-encryptor.enable=true`（默认关闭） | 开启后保存并读取加密字段 | 加解密正确 | MyBatis 拦截器；仅在启用时验证 | 未执行 |

## 15. SSE / WebSocket 推送（PUSH）

> 见 U-03：默认全部关闭；以下用例需要在测试环境把 `sse.enabled=true` / `websocket.enabled=true` 和前端 `VITE_APP_SSE` / `VITE_APP_WEBSOCKET` 打开。
>
> **2026-10-30 更新**：WebSocket 模块已经在 T7.2 删除，RG-PUSH-02 作废；SSE 保留。

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-PUSH-01 | P1 | API+UI | `sse.enabled=true`（`/resource/sse`），`VITE_APP_SSE=true` | 登录后进入首页（`layout/index.vue` 调 `initSSE`），在另一个会话发布公告（`/system/notice`） | 浏览器收到推送并提示；断线后自动重连 | `SseEmitterManager`（Redisson topic）+ Boot 3.5 / Undertow 异步；`sse` 路径被排除在 Sa-Token 拦截外，认证方式需确认 | 未执行 |
| ~~RG-PUSH-02~~ | — | — | 作废（T7.2 已删除 `sparkone-common-websocket`） | — | — | — | |
| RG-PUSH-03 | P1 | API | `sse.enabled=false`（当前默认），WebSocket 已移除 | 启动并登录 | 不报错；前端不尝试建立 SSE 或 WebSocket 连接 | 开关组合下的 Bean 条件装配；T7.2、T7.3 的移除 | 未执行 |
| RG-PUSH-04 | P2 | API+UI | 多实例（若有），`sse.enabled=true` | 两个后端实例，用户连接实例 1，在实例 2 触发推送 | 用户能收到（经 Redis 发布订阅转发） | Redisson 3.52 topic 监听（`SseTopicListener`） | 未执行 |

## 16. 定时任务（JOB）

> 见 U-04。

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-JOB-01 | P0 | API | SnailJob 已移除（T7.1，D-16） | 启动并运行一段时间 | 正常启动；日志里没有任何 SnailJob、gRPC 相关输出；默认配置（`sparkone.sso-sync.enabled=false`）下不注册 `TenantSsoSyncJob` | 移除 SnailJob 依赖（T7.1） | 未执行 |
| RG-JOB-04 | P1 | API | `sparkone.sso-sync.enabled=true`，临时把 `sparkone.sso-sync.cron` 设为 `0 * * * * ?`；租户已配置 SSO 并开启同步 | 等待 1 分钟 | 任务触发，租户 SSO 同步日志新增一条 `trigger_type=AUTO` 的记录；恢复 cron 后按每天 02:00 执行 | SnailJob 换成 Spring 调度（T7.1）；生产是否开启见 D-17 | 未执行 |
| RG-JOB-05 | P2 | API | 两个实例，并且都开启 `sparkone.sso-sync.enabled` | 等同一个 cron 时刻触发 | 只有一个实例输出 `[tenantSsoSyncJob] done`，另一个输出「本次跳过」（T7.1 本地已验证） | Redisson 任务锁（租约 10 分钟，执行完不释放） | 未执行 |

## 17. actuator 与监控访问控制（ACT）

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-ACT-01 | P0 | API | prod profile，已设置 `MONITOR_USERNAME` / `MONITOR_PASSWORD` | 不带凭据访问 `/actuator/health`、`/actuator/info` | 401 | `SecurityConfig` 的 `SaServletFilter` 在 Boot 3.5 / Sa-Token 1.45 下是否仍覆盖 `/actuator/**` | 未执行 |
| RG-ACT-02 | P0 | API | 同上 | 带正确 Basic 凭据访问 `/actuator/health`；带错误凭据访问 | 正确凭据 200（`show-details: WHEN_AUTHORIZED`）；错误凭据 401 | Basic 校验逻辑 | 未执行 |
| RG-ACT-03 | P0 | API | prod profile，**未设置**监控账号密码（T1.6 实现后） | 访问 `/actuator/**`，包括用 `admin:admin` 的 Basic 凭据 | 全部 401（不放行，也不使用默认 admin / admin） | T1.6 | 未执行 |
| RG-ACT-04 | P0 | API | prod profile | 访问 `/actuator/logfile`、`/env`、`/heapdump`、`/beans`、`/metrics` | 均不可访问（404 / 401）；`logfile` 按 D-10 结论从 exposure 移除 | Boot 3.5 对端点暴露的行为；`management.endpoints.web.exposure.include` | 未执行 |
| RG-ACT-05 | P1 | API | 带凭据 | 访问 `/actuator/health` 详情 | 数据库、Redis 状态正常；无敏感信息（密码、连接串）泄露 | Micrometer 1.15.12 | 未执行 |
| ~~RG-ACT-06~~ | — | — | 作废（T7.2 已移除 Spring Boot Admin 残留）。actuator 鉴权改为读取 `sparkone.actuator.*`，环境变量仍然是 `MONITOR_*`，由 RG-ACT 的其他用例覆盖 | — | — | — | |
| RG-ACT-07 | P2 | API | dev profile | 无凭据访问 `/actuator/health` | 与 prod 行为一致（过滤器对所有 profile 生效） | 同 RG-ACT-01 | 未执行 |
| RG-ACT-08 | P1 | API+UI | 已登录且有权限 | `GET /monitor/cache`（`CacheController`）、`/monitor/online`、`/monitor/operlog` | 需登录和对应权限；Redis 信息正确显示 | Redis 升级后 INFO 结果解析 | 未执行 |

## 18. 数据库迁移（DB，Flyway）

> 阶段 3 实施后适用，按 plan 推断，实施后需修订。

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-DB-01 | P0 | API | 空 PostgreSQL | 启动应用，让 Flyway 执行基线脚本 | 全部表与初始数据（超管、租户 `000000`、菜单、字典）建好；应用启动并可登录 | Flyway 11.7.2 + `flyway-database-postgresql`；基线脚本与现网一致 | 未执行 |
| RG-DB-02 | P0 | API | 已有环境，基线已落地（T3.5） | 启动应用 | `flyway_schema_history` 有基线记录，不重复建表，不破坏数据；校验通过 | 现网结构与基线不一致会导致 validate 失败 | 未执行 |
| RG-DB-03 | P1 | API | 增加一个测试迁移 `V2__...sql` | 启动；再次启动；修改已提交脚本后启动 | 迁移只执行一次；校验和被改动时拒绝启动 | 迁移规范（T3.4） | 未执行 |
| RG-DB-04 | P1 | API | 空库跑完 Flyway | 对照现网库的表结构 diff（表、索引、约束、默认值） | 无差异或差异均有说明 | 历史 SQL 缺失（R-05） | 未执行 |
| RG-DB-05 | P1 | API | 多实例同时启动 | 两个实例同时启动 | 只有一个执行迁移，另一个等待 | Flyway PostgreSQL 的锁机制 | 未执行 |

## 20. 用户端 H5（user-ui）主流程（H5）

> 路由见 `user-ui/src/router/index.ts`：以 `user-ui/src/router/index.ts` 实际路由为准（登录、免登、首页、个人中心）；使用 Vue 3 + Vant，Hash 路由。

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-H5-01 | P0 | UI | 移动端浏览器或 Chrome 模拟器 | 打开 `/#/login`，账号密码 + 验证码登录；刷新；退出 | 登录成功进入首页；刷新保持登录；退出后回到登录页 | axios 1.8→>1.19、vue 3.5.x、vue-router、pinia 升级；路由守卫（`meta.noAuth`） | 未执行 |
| RG-H5-02 | P0 | UI | 企微内打开 H5 | `/#/silent` 免登 → 首页 | 无感登录进入首页（见 RG-SOC-03）；失败时有提示并回退到登录页 | 同上 | 未执行 |
| RG-H5-08 | P1 | UI | 未登录 | 直接访问 `/#/profile` | 跳转登录页，登录后回到目标页 | 路由守卫 | 未执行 |
| RG-H5-09 | P1 | UI | T4.2 完成 | `npm ci && npm run build`；本地预览 | 构建成功，`npm audit --omit=dev` 严重 / 高危清零或有记录；产物能在手机浏览器打开 | 前端依赖升级 | 未执行 |
| RG-H5-10 | P2 | UI | 多租户域名 | 用不同租户子域名打开 H5 | 品牌显示该租户；数据只含本租户 | `X-Tenant-Code` 请求头 | 未执行 |

## 21. 管理端 web 前端通用（FE）

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-FE-01 | P0 | UI | T4.1 完成；`web/` 有 lockfile | `npm ci && npm run build:prod` | 构建成功无错误；`npm audit --omit=dev` 高危清零或有记录 | vue、axios、vite、Element Plus 等升级 | 未执行 |
| RG-FE-02 | P0 | UI | 前后端已联调 | 依次打开：首页、用户、角色、菜单、部门、字典、参数、通知、操作日志、登录日志、在线用户、缓存监控、租户管理、租户套餐、OSS、客户端 | 页面全部能打开，无控制台报错；列表、搜索、分页、新增 / 编辑弹窗可用 | Element Plus 升级后 Table / Pagination / Dialog / Form 校验变化；路由动态加载 | 未执行 |
| RG-FE-04 | P1 | UI | 同上 | 主题 / 全屏 / 标签页 / 面包屑 / 国际化切换 | 功能正常 | Element Plus、vueuse 升级 | 未执行 |
| RG-FE-05 | P1 | UI | 同上 | 登录后检查网络面板 | 请求头带 `Authorization`、`clientid`；开发代理 `/dev-api` 正常；无 CORS 报错 | axios 升级后 header 处理 | 未执行 |
| ~~RG-FE-06~~ | — | — | 作废（Spring Boot Admin 和 SnailJob 的控制台入口变量已在 T7.1、T7.2 删除） | — | — | — | |

## 22. 其他系统功能（SYS）

| ID | 优先级 | 类型 | 前置条件 | 步骤 | 预期结果 | 升级风险 | 结果 |
|---|---|---|---|---|---|---|---|
| RG-SYS-01 | P1 | API+UI | 管理员 | 字典类型 / 数据、参数配置、通知公告、岗位、部门增删改查；刷新缓存 | 正常；字典翻译在列表中生效 | 翻译模块；Redisson 缓存 | 未执行 |
| RG-SYS-02 | P1 | API+UI | 管理员 | 客户端管理（`/system/client`）新增 / 修改 | 保存成功；登录时 `clientid` 校验按新配置生效 | 校验与缓存 | 未执行 |
| RG-SYS-03 | P1 | API | 无 | 执行一次新增 / 修改 / 删除后查看操作日志（`/monitor/operlog`） | 日志含请求参数、响应、操作人；密码等敏感字段脱敏 | `sparkone-common-log` 切面；Jackson 序列化；AOP 在 Spring 6.2 下是否生效 | 未执行 |
| RG-SYS-04 | P1 | API | 无 | 快速重复提交同一表单、触发限流接口 | 第二次被拒绝（重复提交 / 限流提示） | `sparkone-common-idempotent` / `ratelimiter` 依赖 Redisson 3.52 | 未执行 |
| RG-SYS-05 | P1 | API | 无 | 查询带手机号等敏感字段的用户列表 | 按规则脱敏展示 | `sparkone-common-sensitive` 的 Jackson 序列化器注册 | 未执行 |
| RG-SYS-06 | P2 | API | 无 | 调用 `DashboardController`、`UserDashboardController`、`DashboardOverviewController` 对应接口 | 统计数据正确 | PostgreSQL 聚合 | 未执行 |
| RG-SYS-07 | P2 | API | 无 | 以 `Accept-Language: en-US` 请求会出错的接口 | 返回英文提示 | i18n | 未执行 |

---

## 附：用例统计

共 117 条（P0 48 / P1 55 / P2 14）。

| 区域 | 条数 |
|---|---|
| BASE 启动基线 | 6 |
| CFG 配置安全 | 6 |
| AUTH 登录与验证码 | 12 |
| SOC 第三方登录 | 12 |
| TEN 租户 | 13 |
| PERM 菜单与按钮权限 | 8 |
| DATA 数据权限 | 5 |
| FILE 文件 / OSS | 8 |
| XLS Excel | 5 |
| WF 工作流 | 1 |
| ENC 接口加密 | 7 |
| PUSH 推送 | 3 |
| JOB 定时任务 | 3 |
| ACT actuator | 7 |
| DB Flyway | 5 |
| H5 user-ui | 5 |
| FE web 前端通用 | 4 |
| SYS 其他系统功能 | 7 |

## 待人工确认事项

1. 工作流（U-01）是否有业务在使用？没有的话 RG-WF 可整节裁剪。
2. 生产环境的接口加密、SSE / WebSocket、SnailJob 是否开启（U-02 / U-03 / U-04）？决定 RG-ENC / RG-PUSH / RG-JOB-04 是否进入正式回归。
3. 企微、MaxKey、TopIAM 哪些租户在用，是否有测试账号（U-05）？
4. 业务方还有哪些必须覆盖的场景？请补充到对应区域，并给出优先级。
5. 外部依赖（阿里云 OSS、短信、邮件）的测试环境和凭据由谁提供（U-08）？

## 冒烟子集

冒烟子集为上文全部优先级为 P0 的用例，执行时按优先级列筛选即可，不再单独维护副本。

## T2.8 影响说明（2026-10-30，主会话补充）

- **S-02**：非业务异常（系统异常、MyBatis 异常、缺少必填参数等）改为返回固定文案「发生未知异常，请联系管理员」之类，不再回传异常详情。
  - RG-XLS-06：上传非 Excel 或空文件时，预期提示要按新文案复核（空文件返回「上传文件不能为空」）。
  - RG-SYS-07：固定文案不走 i18n，英文环境下这几类提示会是中文，预期要据此调整。
- **404**：msg 变成「请求地址不存在」，HTTP 状态仍是 200，code 在响应体里。
- **S-07**：`/auth/tenant/list` 按 IP 限流 20 次/分钟，超过返回「访问过于频繁」。执行租户相关用例时如果连续调用，要留出间隔。
- **S-06**：SSE 的 `/send`、`/sendAll` 接口已删除（前端没有调用）。
- **S-08**：退出登录后，旧 token 应**立即**失效（之前大约有 5 秒窗口）。建议把这一项写进 RG-AUTH 的退出登录用例。
- **D-15**：登录日志的归属地不再带末尾的国家码。


