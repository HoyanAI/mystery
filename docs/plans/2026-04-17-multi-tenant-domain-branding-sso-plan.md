# 多租户域名品牌化 + 第三方登录集成 — 实施计划

> 继承自 SparkOne 仓库的历史实施计划。其中的 `docs/plans/2026-04-17-tenant-branding-*.sql` 脚本已并入 Flyway 基线，mystery 不再单独保留；新增表结构一律走 `sparkone-admin` 的 Flyway 迁移。Phase 10 的 Dashboard 业务统计项已删除，后台首页只保留系统级统计。

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** 为 SparkOne 实现按租户子域名访问的品牌化管理端，支持每租户独立的登录页/Dashboard 定制、钉钉/企业微信/飞书三方登录与每日通讯录同步。

**Architecture:** Nginx 泛域名 → 正则解出 `tenant_code` 注入 `X-Tenant-Code` → 后端 Filter 解析租户上下文；前端按 `tenant_code` 从约定目录 `web/src/views/tenant/<code>/` 动态加载登录页与 Dashboard（`root/` 目录为兜底）；三方登录凭证按租户存 `sys_tenant_sso_config`，SnailJob 每日凌晨通过 `PlatformUserFetcher` 拉通讯录做 upsert，手机号为匹配键，未匹配用户拒绝登录。

**Tech Stack:**
- 后端：Spring Boot 3.4.6 · Sa-Token 1.42 · MyBatis-Plus 3.5.12 · JustAuth 1.16.7 · SnailJob 1.5.0 · Redisson · `sparkone-common-encrypt`(AES)
- 前端：Vue 3 · Vite · TypeScript · Pinia · Element Plus · ECharts · Vitest 3.1.2
- 基础设施：Nginx(泛域名 + wildcard SSL) · Redis
- 开发域名：`lvh.me`（公共通配 DNS，解析至 127.0.0.1）

**设计文档：** `docs/plans/2026-04-17-multi-tenant-domain-branding-sso-design.md`

---

## Phase 0 · 前置准备

### Task 0.1：创建 worktree 与分支

**Step 1：** 从当前分支新建 worktree 供本次任务独立开发。
```bash
git worktree add ../SparkOne-tenant-branding -b feat/tenant-branding
cd ../SparkOne-tenant-branding
```
**Step 2：** 验证分支。
```bash
git branch --show-current
```
**Expected：** `feat/tenant-branding`

### Task 0.2：Review 设计文档

**Step 1：** 完整读一遍 `docs/plans/2026-04-17-multi-tenant-domain-branding-sso-design.md`，重点确认：
- 子域名规则 `admin-<code>.sparkone.com`
- `tenant_code` 字段 + `login_mode` 枚举
- `sys_tenant_sso_config` 字段与 `is_dept_master` 互斥约束
- D1 策略（未匹配拒绝登录）+ 每日 2:00 同步
- 兜底页面 `root/login.vue` 与 `root/dashboard.vue` 是生产级，不是占位

### Task 0.3：Review 中发现的加强项（执行时按此处理）

实施过程中必须处理这 10 条（设计稿未细化但必须落实）：

1. `AuthController.login()` 保留 `tenantId`，新增 `tenantCode`，二选一；服务层统一转 `tenantId`。
2. `X-Tenant-Code` 与 token 冲突时：有 token 且 `token.tenantId` 与 header `tenantCode` 对应的 tenantId 不一致 → 401。
3. SSO `state` 用 HMAC-SHA256 签名（payload=`tenantCode|platform|nonce|ts`），回调验签 + Redis 一次性 nonce（TTL 5 min）。
4. 租户 brand 更新后立即 DEL Redis key `tenant:brand:{code}`。
5. Filter 查库找不到 tenant_code → HTTP 404 而不是 500。
6. JustAuth 1.16.7 的飞书支持：先写 `FeishuAuthRequest` 兜底（实现 `AuthRequest` 接口），若 `AuthLarkRequest` 可用再替换。
7. 调度器用 SnailJob（确认过 `sparkone-common-job` 依赖）。
8. 同步用户的密码字段：`PasswordEncoder.encode(UUID.randomUUID().toString())`，保证永不可登。
9. `AuthController.tenantList()` 接口：保留但仅当 `X-Tenant-Code=root` 时返回数据，其他租户 403（避免信息泄露）。
10. Nginx 配置用 `map` 指令（而不是 `if` 嵌套），避免 nginx-if-is-evil 陷阱。

---

## Phase 1 · 数据库迁移

### Task 1.1：生成 migration SQL 文件

**Files:**
- Create: `docs/plans/2026-04-17-tenant-branding-migrations.sql`

**Step 1：** 创建 SQL 文件，内容：

```sql
-- ============================================================
-- 2026-04-17 多租户品牌化 + SSO 数据库迁移
-- ============================================================

-- 1. sys_tenant 扩展
ALTER TABLE sys_tenant
  ADD COLUMN tenant_code   VARCHAR(32)  NULL COMMENT '租户短代码（子域名前缀，全小写字母数字）' AFTER tenant_id,
  ADD COLUMN login_mode    VARCHAR(16)  NOT NULL DEFAULT 'BOTH' COMMENT '登录方式 PASSWORD_ONLY/SSO_ONLY/BOTH' AFTER tenant_code,
  ADD COLUMN logo_url      VARCHAR(500) NULL COMMENT '租户 logo（登录页、顶栏显示）' AFTER login_mode,
  ADD COLUMN brand_name    VARCHAR(100) NULL COMMENT '品牌名称（登录页标题，空则用 companyName）' AFTER logo_url,
  ADD UNIQUE KEY uk_tenant_code (tenant_code);

UPDATE sys_tenant SET tenant_code = 'root'
 WHERE tenant_id = '000000' AND (tenant_code IS NULL OR tenant_code = '');

-- 2. sys_dept 同步来源标记
ALTER TABLE sys_dept
  ADD COLUMN sso_source       VARCHAR(32)  NULL COMMENT '同步来源 dingtalk/wecom/feishu，NULL 表示手工创建',
  ADD COLUMN sso_external_id  VARCHAR(100) NULL COMMENT '平台方部门 ID',
  ADD KEY idx_sso (sso_source, sso_external_id);

-- 3. 租户级 SSO 凭证配置
CREATE TABLE sys_tenant_sso_config (
  id              BIGINT        NOT NULL PRIMARY KEY COMMENT '主键',
  tenant_id       VARCHAR(20)   NOT NULL COMMENT '租户ID',
  platform        VARCHAR(32)   NOT NULL COMMENT '平台 dingtalk/wecom/feishu',
  app_id          VARCHAR(200)  NULL     COMMENT '应用 AppKey / ClientId',
  app_secret      VARCHAR(500)  NULL     COMMENT '应用 AppSecret（AES 加密存储）',
  corp_id         VARCHAR(200)  NULL     COMMENT '企业 ID',
  agent_id        VARCHAR(100)  NULL     COMMENT '自建应用 AgentId',
  redirect_uri    VARCHAR(500)  NULL     COMMENT 'OAuth 回调地址',
  sync_enabled    TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否开启通讯录同步',
  login_enabled   TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否允许此平台登录',
  is_dept_master  TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '是否为部门架构权威源（每租户只允许一个为1）',
  extra_config    JSON          NULL     COMMENT '其他扩展配置',
  create_dept     BIGINT        NULL,
  create_by       BIGINT        NULL,
  create_time     DATETIME      NULL,
  update_by       BIGINT        NULL,
  update_time     DATETIME      NULL,
  UNIQUE KEY uk_tenant_platform (tenant_id, platform),
  KEY idx_tenant (tenant_id)
) COMMENT='租户第三方登录/同步配置';

-- 4. SSO 同步日志
CREATE TABLE sys_tenant_sso_sync_log (
  id              BIGINT        NOT NULL PRIMARY KEY COMMENT '主键',
  tenant_id       VARCHAR(20)   NOT NULL COMMENT '租户ID',
  platform        VARCHAR(32)   NOT NULL COMMENT '平台',
  trigger_type    VARCHAR(16)   NOT NULL COMMENT 'AUTO(定时) / MANUAL(手动)',
  status          VARCHAR(16)   NOT NULL COMMENT 'SUCCESS/PARTIAL/FAILED',
  total_count     INT           NOT NULL DEFAULT 0,
  created_count   INT           NOT NULL DEFAULT 0,
  updated_count   INT           NOT NULL DEFAULT 0,
  failed_count    INT           NOT NULL DEFAULT 0,
  error_message   TEXT          NULL,
  cost_ms         BIGINT        NULL     COMMENT '耗时毫秒',
  create_time     DATETIME      NOT NULL,
  KEY idx_tenant_time (tenant_id, create_time)
) COMMENT='租户 SSO 同步日志';
```

**Step 2：** 在本地 MySQL 执行（通过 Navicat/DBeaver 或 mysql CLI）。

**Step 3：** 校验表结构：
```sql
DESC sys_tenant;
DESC sys_dept;
DESC sys_tenant_sso_config;
DESC sys_tenant_sso_sync_log;
SELECT tenant_id, tenant_code, login_mode FROM sys_tenant WHERE tenant_id='000000';
```
**Expected：** `tenant_code='root'`, `login_mode='BOTH'`

**Step 4：** Commit。
```bash
git add docs/plans/2026-04-17-tenant-branding-migrations.sql
git commit -m "feat(db): tenant branding + sso schema migrations"
```

---

## Phase 2 · 后端实体与基础设施

### Task 2.1：扩展 `SysTenant` 实体

**Files:**
- Modify: `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/domain/SysTenant.java`
- Modify: `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/domain/vo/SysTenantVo.java`
- Modify: `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/domain/bo/SysTenantBo.java`

**Step 1：** 在 `SysTenant.java` 对应字段注解下增加 4 个字段（紧跟 `tenantId` 字段之后）：
```java
/** 租户短代码（子域名前缀） */
private String tenantCode;

/** 登录方式 PASSWORD_ONLY / SSO_ONLY / BOTH */
private String loginMode;

/** 租户 Logo URL */
private String logoUrl;

/** 品牌名称 */
private String brandName;
```

**Step 2：** 同步给 `SysTenantVo`（@AutoMapper 自动映射，但显式字段可读性更好）和 `SysTenantBo`（新增 `@NotBlank` 校验于 `tenantCode` on insert）。

**Step 3：** `SysTenantBo` 的 `tenantCode` 加 `@Pattern(regexp="^[a-z0-9]{2,32}$")` 规则。

**Step 4：** 编译通过。
```bash
mvn -pl sparkone-modules/sparkone-system -am compile -DskipTests
```
**Expected：** BUILD SUCCESS

**Step 5：** Commit。
```bash
git add sparkone-modules/sparkone-system/src/main/java/org/dromara/system/domain/
git commit -m "feat(system): add tenant_code/login_mode/logo/brand fields to SysTenant"
```

### Task 2.2：新建 `SysTenantSsoConfig` 实体族

**Files:**
- Create: `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/domain/SysTenantSsoConfig.java`
- Create: `.../domain/bo/SysTenantSsoConfigBo.java`
- Create: `.../domain/vo/SysTenantSsoConfigVo.java`
- Create: `.../mapper/SysTenantSsoConfigMapper.java`

**Step 1：** 照现有 `SysSocial.java` 格式复制一份模板，字段对应 SQL。核心字段：
```java
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_tenant_sso_config")
public class SysTenantSsoConfig extends TenantEntity {
    @TableId(value = "id")
    private Long id;
    private String platform;      // dingtalk/wecom/feishu
    private String appId;
    @EncryptField(algorithm = AlgorithmType.AES)   // sparkone-common-encrypt
    private String appSecret;
    private String corpId;
    private String agentId;
    private String redirectUri;
    private Boolean syncEnabled;
    private Boolean loginEnabled;
    private Boolean isDeptMaster;
    private String extraConfig;   // JSON 字符串
}
```

**Step 2：** `SysTenantSsoConfigBo` 继承 `BaseEntity`，字段 + 校验 `@NotBlank platform`、`@Pattern platform in (dingtalk,wecom,feishu)`。

**Step 3：** `SysTenantSsoConfigVo` 加 `@Sensitive` 对 `appSecret` 脱敏（参考 `SysUserVo` 的 `phonenumber`）。

**Step 4：** `SysTenantSsoConfigMapper extends BaseMapperPlus<SysTenantSsoConfig, SysTenantSsoConfigVo>`。

**Step 5：** 编译 + commit。
```bash
mvn -pl sparkone-modules/sparkone-system -am compile -DskipTests
git add sparkone-modules/sparkone-system/src/main/java/org/dromara/system/
git commit -m "feat(system): add SysTenantSsoConfig entity + mapper"
```

### Task 2.3：新建 `SysTenantSsoSyncLog` 实体 + Mapper

**Files:**
- Create: `.../domain/SysTenantSsoSyncLog.java`
- Create: `.../domain/vo/SysTenantSsoSyncLogVo.java`
- Create: `.../mapper/SysTenantSsoSyncLogMapper.java`

照 2.2 同构。字段：`id, tenantId, platform, triggerType, status, totalCount, createdCount, updatedCount, failedCount, errorMessage, costMs, createTime`。

**Step 1～3：** 同 Task 2.2 结构。

**Step 4：** Commit。
```bash
git add sparkone-modules/sparkone-system/src/main/java/org/dromara/system/
git commit -m "feat(system): add SysTenantSsoSyncLog entity + mapper"
```

---

## Phase 3 · 租户上下文解析 Filter

### Task 3.1：新建 `TenantResolveFilter`

**Files:**
- Create: `sparkone-common/sparkone-common-tenant/src/main/java/org/dromara/common/tenant/filter/TenantResolveFilter.java`
- Create: `sparkone-common/sparkone-common-tenant/src/main/java/org/dromara/common/tenant/config/TenantResolveFilterConfig.java`

**Step 1：** Filter 逻辑（关键伪代码，完整实现写完整）：
```java
@Slf4j
@Component
@RequiredArgsConstructor
public class TenantResolveFilter extends OncePerRequestFilter {

    private static final String HEADER = "X-Tenant-Code";
    private static final String PARAM = "tenant";
    private final TenantBrandService tenantBrandService;
    private final Environment env;

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws ServletException, IOException {
        String code = req.getHeader(HEADER);
        if (StrUtil.isBlank(code)) {
            // dev 回落
            if (Arrays.asList(env.getActiveProfiles()).contains("dev")) {
                code = req.getParameter(PARAM);
                if (StrUtil.isBlank(code)) {
                    code = env.getProperty("sparkone.dev.default-tenant-code", "root");
                }
            }
        }
        if (StrUtil.isNotBlank(code)) {
            String tenantId = tenantBrandService.getTenantIdByCode(code);
            if (tenantId == null) {
                resp.sendError(HttpStatus.NOT_FOUND.value(), "Unknown tenant_code: " + code);
                return;
            }
            // 有 token 时校验一致性（加强项 #2）
            if (StpUtil.isLogin() && !tenantId.equals(LoginHelper.getTenantId())) {
                resp.sendError(HttpStatus.UNAUTHORIZED.value(), "Tenant context mismatch");
                return;
            }
            TenantHelper.setDynamic(tenantId, true);
        }
        try {
            chain.doFilter(req, resp);
        } finally {
            TenantHelper.clearDynamic();
        }
    }
}
```

**Step 2：** `TenantResolveFilterConfig` 把 filter 注册到 `/api/*`，order = 在 Sa-Token 之后（读取上下文需要）。

**Step 3：** 编译。
```bash
mvn -pl sparkone-common/sparkone-common-tenant -am compile -DskipTests
```
**Expected：** BUILD SUCCESS

**Step 4：** Commit。
```bash
git add sparkone-common/sparkone-common-tenant/
git commit -m "feat(tenant): resolve filter maps X-Tenant-Code to tenant context"
```

### Task 3.2：`TenantBrandController` + `TenantBrandService`

**Files:**
- Create: `sparkone-admin/src/main/java/org/dromara/web/controller/TenantBrandController.java`
- Create: `sparkone-admin/src/main/java/org/dromara/web/service/TenantBrandService.java`
- Create: `sparkone-admin/src/main/java/org/dromara/web/domain/vo/TenantBrandVo.java`

**Step 1：** `TenantBrandVo` 字段：`tenantId, tenantCode, brandName, logoUrl, loginMode, ssoPlatforms (List<String>)`.

**Step 2：** `TenantBrandService.getByCode(String code)` 逻辑：
```java
@Cacheable(cacheNames = "tenant:brand", key = "#code")
public TenantBrandVo getByCode(String code) { ... }

public String getTenantIdByCode(String code) { ... }   // 给 Filter 用

@CacheEvict(cacheNames = "tenant:brand", key = "#code")
public void evictCache(String code) { }               // 租户更新后调用
```
读 `sys_tenant` + `sys_tenant_sso_config where login_enabled=1` 聚合 `ssoPlatforms`。

**Step 3：** Controller：
```java
@SaIgnore
@GetMapping("/tenant/brand")
public R<TenantBrandVo> brand(HttpServletRequest req) {
    String code = req.getHeader("X-Tenant-Code");
    if (StrUtil.isBlank(code)) return R.fail(400, "missing tenant context");
    return R.ok(tenantBrandService.getByCode(code));
}
```

**Step 4：** 单元测试 `TenantBrandServiceTest` —— 插入 mock 数据验证 cache hit。
```java
@SpringBootTest
class TenantBrandServiceTest {
    @Autowired TenantBrandService svc;
    @Test void getByCode_returnsDataAndCaches() {
        TenantBrandVo v1 = svc.getByCode("root");
        assertEquals("000000", v1.getTenantId());
    }
}
```
Run: `mvn -pl sparkone-admin test -Dtest=TenantBrandServiceTest`
**Expected：** PASS

**Step 5：** Commit。
```bash
git add sparkone-admin/src/
git commit -m "feat(web): tenant brand endpoint + redis cache"
```

### Task 3.3：在 `SysTenantServiceImpl.update*()` 中失效缓存

**Files:**
- Modify: `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/service/impl/SysTenantServiceImpl.java`

**Step 1：** 找到 `updateByBo / update` 方法，成功返回前调 `tenantBrandService.evictCache(tenant.getTenantCode())`（注意模块依赖：`sparkone-admin` 依赖 `sparkone-system`，反过来不行 —— 把 evictCache 通过事件/`ApplicationEventPublisher` 解耦）。

**Step 2：** 引入 `TenantBrandUpdatedEvent` + `@EventListener` 做缓存失效。

**Step 3：** 编译 + commit。

---

## Phase 4 · 密码登录支持 `tenantCode`

### Task 4.1：`LoginBody` 加字段

**Files:**
- Modify: `sparkone-admin/src/main/java/org/dromara/web/domain/vo/LoginBody.java`

**Step 1：** 添加 `private String tenantCode;`。
**Step 2：** 兼容：`tenantCode` 与 `tenantId` 二选一，都没有 → 下一步的 checkTenant 抛 400。

### Task 4.2：`SysLoginService.checkTenant` 支持 code 查询

**Files:**
- Modify: `sparkone-admin/src/main/java/org/dromara/web/service/SysLoginService.java`

**Step 1：** 在 `checkTenant` 入口处：
```java
if (StrUtil.isBlank(loginBody.getTenantId()) && StrUtil.isNotBlank(loginBody.getTenantCode())) {
    SysTenantVo t = sysTenantService.queryByTenantCode(loginBody.getTenantCode());
    if (t == null) throw new ServiceException("租户不存在");
    loginBody.setTenantId(t.getTenantId());
}
```

**Step 2：** 在 `SysTenantService` / `Impl` 添加 `queryByTenantCode(String code)`：`lambdaQuery().eq(SysTenant::getTenantCode, code).one()`。

**Step 3：** 单元测试：
```java
@Test void login_byTenantCode_resolvesToTenantId() {
    LoginBody b = new LoginBody();
    b.setTenantCode("root");
    b.setUsername("admin");
    b.setPassword("admin123");
    // ... stub and assert
}
```

**Step 4：** Commit。

### Task 4.3：`AuthController.tenantList()` 加权限

**Files:**
- Modify: `sparkone-admin/src/main/java/org/dromara/web/controller/AuthController.java`

**Step 1：** 找到 `tenantList()` 方法（约 L202），改为：
```java
String code = request.getHeader("X-Tenant-Code");
if (!"root".equals(code)) {
    return R.fail(403, "forbidden");
}
```

**Step 2：** Commit。

---

## Phase 5 · SSO 配置管理（CRUD）

### Task 5.1：`TenantSsoConfigService` + Impl

**Files:**
- Create: `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/service/ITenantSsoConfigService.java`
- Create: `.../service/impl/TenantSsoConfigServiceImpl.java`

**Step 1：** 接口方法：
```java
List<SysTenantSsoConfigVo> listByTenant(String tenantId);
SysTenantSsoConfigVo getByTenantAndPlatform(String tenantId, String platform);
void saveOrUpdate(SysTenantSsoConfigBo bo);
void delete(Long id);
List<String> enabledLoginPlatforms(String tenantId);   // 给 TenantBrandService 用
```

**Step 2：** `saveOrUpdate` 里校验 `is_dept_master`：同租户只允许一个为 true。
```java
if (bo.getIsDeptMaster()) {
    baseMapper.update(null,
        Wrappers.<SysTenantSsoConfig>lambdaUpdate()
            .eq(SysTenantSsoConfig::getTenantId, tenantId)
            .ne(Objects.nonNull(bo.getId()), SysTenantSsoConfig::getId, bo.getId())
            .set(SysTenantSsoConfig::getIsDeptMaster, false));
}
```

**Step 3：** 单元测试覆盖 `is_dept_master` 互斥。

**Step 4：** Commit。

### Task 5.2：`TenantSsoConfigController`

**Files:**
- Create: `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/controller/TenantSsoConfigController.java`

**Step 1：** 接口：
```java
@RestController
@RequestMapping("/system/tenant/sso")
public class TenantSsoConfigController {
    @SaCheckPermission("tenant:sso:query")
    @GetMapping("/list")  // 当前租户
    @SaCheckPermission("tenant:sso:edit")
    @PostMapping  @PutMapping
    @SaCheckPermission("tenant:sso:edit")
    @DeleteMapping("/{id}")
}
```

**Step 2：** 权限枚举：在 `sys_menu` 表加 `tenant:sso:query` / `tenant:sso:edit` / `tenant:sso:sync`。SQL 作为新文件 `docs/plans/2026-04-17-tenant-branding-permissions.sql` 提交（别混进原迁移）。

**Step 3：** Commit。

---

## Phase 6 · SSO 登录流程

### Task 6.1：`SocialAuthStateHolder`（state HMAC 签名）

**Files:**
- Create: `sparkone-admin/src/main/java/org/dromara/web/util/SocialAuthStateHolder.java`

**Step 1：** 方法：
```java
String sign(String tenantCode, String platform)         // 返回 base64(payload.hmac)
SocialStatePayload verify(String state)                // 返回 (tenantCode, platform)，抛异常 = 验失败
```
内部用 `HmacUtils` + `application.yml` 的 `sparkone.social.state-secret`。nonce 存 Redis `sso:nonce:{nonce}` TTL 300s，校验后 delete 防重放。

**Step 2：** 单元测试验证签名正反双向。

**Step 3：** Commit。

### Task 6.2：`SocialLoginController` 新增 `authorize` + `callback`

**Files:**
- Create: `sparkone-admin/src/main/java/org/dromara/web/controller/SocialLoginController.java`
- Modify: `sparkone-admin/src/main/java/org/dromara/web/service/impl/SocialAuthStrategy.java`

**Step 1：** `GET /auth/social/authorize?platform=xxx`：
```java
String code = req.getHeader("X-Tenant-Code");
SysTenantSsoConfigVo cfg = ssoConfigService.getByTenantAndPlatform(tenantId, platform);
AuthRequest jauth = buildAuthRequest(cfg);
String state = stateHolder.sign(code, platform);
return R.ok(jauth.authorize(state));
```

**Step 2：** `POST /auth/social/callback`：
```java
SocialStatePayload s = stateHolder.verify(body.getState());   // 验签 + nonce 消费
AuthRequest jauth = buildAuthRequest(ssoConfigService.getByTenantAndPlatform(tenantId, s.platform()));
AuthResponse<AuthUser> resp = jauth.login(callback);
if (!resp.ok()) throw new ServiceException("授权失败");
// D1 按 mobile 匹配
String mobile = resp.getData().getRawUserInfo().getString("mobile");
SysUserVo user = userService.selectByPhonenumber(mobile);
if (user == null) throw new ServiceException("未授权访问，请联系管理员添加账号");
// upsert sys_social
socialService.saveOrUpdate(user.getUserId(), s.platform(), resp.getData());
// Sa-Token 签发
LoginHelper.loginByUserId(user.getUserId());
return R.ok(buildLoginVo());
```

**Step 3：** `buildAuthRequest` 工厂：根据 `cfg.platform` 返回对应 `AuthDingTalkRequest` / `AuthWeChatEnterpriseQrcodeV2Request` / `FeishuAuthRequest`（Task 6.4 实现）。

**Step 4：** 单元测试 mock JustAuth 响应 + mock `sys_user` 查询 + 断言 D1 路径。

**Step 5：** Commit。

### Task 6.3：`POST /auth/social/silent-login`（工作台免登）

**Files:**
- Modify: `sparkone-admin/src/main/java/org/dromara/web/controller/SocialLoginController.java`

**Step 1：** 免登无 state（前端直接传 `{platform, code}`），后端同样调 JustAuth 换用户信息 → D1 校验 → 登录。

**Step 2：** Commit。

### Task 6.4：飞书 `FeishuAuthRequest`

**Files:**
- Create: `sparkone-common/sparkone-common-social/src/main/java/org/dromara/common/social/justauth/FeishuAuthRequest.java`
- Modify: `.../utils/SocialUtils.java:46`（新增 case）

**Step 1：** 先检查 JustAuth 1.16.7 有没有 `AuthLarkRequest`：
```bash
mvn dependency:resolve-sources -pl sparkone-common/sparkone-common-social
grep -r "AuthLarkRequest" ~/.m2/repository/me/zhyd/oauth/JustAuth/1.16.7/
```
有 → 直接 wire 进 `SocialUtils`。

**Step 2：** 没有则写自己的 `FeishuAuthRequest implements AuthRequest`，实现三方方法：
- `authorize(state)` → `https://open.feishu.cn/open-apis/authen/v1/index?...`
- `login(callback)` → `POST /open-apis/authen/v1/access_token`
- `refresh()` → 略

**Step 3：** 单元测试 mock HTTP（OkHttp MockWebServer）。

**Step 4：** Commit。

---

## Phase 7 · 通讯录同步

### Task 7.1：`PlatformUserFetcher` 接口 + DTO

**Files:**
- Create: `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/sso/fetcher/PlatformUserFetcher.java`
- Create: `.../sso/dto/PlatformDept.java`
- Create: `.../sso/dto/PlatformUser.java`

**Step 1：**
```java
public interface PlatformUserFetcher {
    String platform();   // dingtalk/wecom/feishu
    List<PlatformDept> fetchDepts(SysTenantSsoConfigVo cfg);
    List<PlatformUser> fetchUsers(SysTenantSsoConfigVo cfg);
}
public record PlatformDept(String externalId, String parentExternalId, String name, int order) {}
public record PlatformUser(String externalId, String unionId, String name, String mobile,
                           String avatar, String deptExternalId) {}
```

**Step 2：** Commit。

### Task 7.2：`DingTalkUserFetcher`

**Files:**
- Create: `.../sso/fetcher/DingTalkUserFetcher.java`

**Step 1：** 用钉钉 SDK 或直接 `HttpUtil`：
- `POST /gettoken?appkey=&appsecret=` 拿 access_token
- `POST /topapi/v2/department/listsub?access_token=` 递归拉部门树
- `POST /topapi/v2/user/list?access_token=&dept_id=`

**Step 2：** DTO 转换 → `List<PlatformUser/Dept>`。

**Step 3：** 单元测试用 MockWebServer 录响应。

**Step 4：** Commit。

### Task 7.3：`WeComUserFetcher`（类似 DingTalk）

照 7.2 实现。企微 API：`/gettoken` + `/department/list` + `/user/list`。

### Task 7.4：`FeishuUserFetcher`（类似 DingTalk）

飞书：`/auth/v3/tenant_access_token/internal` + `/contact/v3/departments` + `/contact/v3/users`。

### Task 7.5：`TenantSsoSyncService`

**Files:**
- Create: `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/service/ITenantSsoSyncService.java`
- Create: `.../service/impl/TenantSsoSyncServiceImpl.java`

**Step 1：** 核心方法 `sync(tenantId, platform, triggerType)`：

```java
@Transactional(rollbackFor = Exception.class)
public SysTenantSsoSyncLog sync(String tenantId, String platform, String triggerType) {
    RLock lock = redisson.getLock("sso:sync:" + tenantId + ":" + platform);
    if (!lock.tryLock(0, 30, TimeUnit.MINUTES)) {
        throw new ServiceException("同步进行中，请稍后");
    }
    long t0 = System.currentTimeMillis();
    SysTenantSsoConfigVo cfg = ssoConfigService.getByTenantAndPlatform(tenantId, platform);
    PlatformUserFetcher fetcher = fetchers.get(platform);
    SysTenantSsoSyncLog log = new SysTenantSsoSyncLog();
    log.setTenantId(tenantId); log.setPlatform(platform); log.setTriggerType(triggerType);
    try {
        if (cfg.getIsDeptMaster()) syncDepts(cfg, platform, fetcher, log);
        syncUsers(cfg, platform, fetcher, log);
        log.setStatus(log.getFailedCount() > 0 ? "PARTIAL" : "SUCCESS");
    } catch (Exception e) {
        log.setStatus("FAILED"); log.setErrorMessage(e.getMessage());
    } finally {
        log.setCostMs(System.currentTimeMillis() - t0);
        syncLogMapper.insert(log);
        lock.unlock();
    }
    return log;
}
```

**Step 2：** `syncDepts`：
```java
List<PlatformDept> remote = fetcher.fetchDepts(cfg);
// 删本平台同步的部门
deptMapper.delete(Wrappers.<SysDept>lambdaQuery()
    .eq(SysDept::getTenantId, tenantId)
    .eq(SysDept::getSsoSource, platform));
// 按顺序（父在前）插入新部门，维护 external_id → new_id 映射
Map<String, Long> idMap = new HashMap<>();
for (PlatformDept d : topologicalSort(remote)) {
    SysDept dept = new SysDept();
    dept.setTenantId(tenantId);
    dept.setSsoSource(platform);
    dept.setSsoExternalId(d.externalId());
    dept.setParentId(idMap.getOrDefault(d.parentExternalId(), 0L));
    dept.setDeptName(d.name());
    dept.setOrderNum(d.order());
    deptMapper.insert(dept);
    idMap.put(d.externalId(), dept.getDeptId());
}
return idMap;
```

**Step 3：** `syncUsers`：
```java
List<PlatformUser> remote = fetcher.fetchUsers(cfg);
Set<Long> seenUserIds = new HashSet<>();
for (PlatformUser u : remote) {
    if (StrUtil.isBlank(u.mobile())) { log.failedCount++; continue; }
    SysUser existing = userMapper.selectByPhonenumber(tenantId, u.mobile());
    Long deptId = idMap.getOrDefault(u.deptExternalId(), 0L);
    if (existing == null) {
        SysUser nu = new SysUser();
        nu.setTenantId(tenantId);
        nu.setUserName(tenantCode + "_" + u.mobile());
        nu.setNickName(u.name());
        nu.setPhonenumber(u.mobile());
        nu.setDeptId(deptId);
        nu.setAvatar(u.avatar());
        nu.setStatus("0");
        nu.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));  // 不可登
        userMapper.insert(nu);
        log.createdCount++;
        seenUserIds.add(nu.getUserId());
    } else {
        existing.setNickName(u.name());
        existing.setDeptId(deptId);
        existing.setAvatar(u.avatar());
        userMapper.updateById(existing);
        log.updatedCount++;
        seenUserIds.add(existing.getUserId());
    }
    upsertSocialBinding(seenUserIds.last(), platform, u);
}
// 遗弃：本租户 + 有该平台 social binding + 不在 seenUserIds → status=1
userMapper.disableUsersNotIn(tenantId, platform, seenUserIds);
```

**Step 4：** 单元测试覆盖：dept 重建 / user upsert / 遗弃停用 / is_dept_master=false 跳过部门同步。

**Step 5：** Commit。

### Task 7.6：`TenantSsoSyncJob`（SnailJob）

**Files:**
- Create: `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/job/TenantSsoSyncJob.java`

**Step 1：** SnailJob 风格：
```java
@Component
@JobExecutor(name = "tenantSsoSyncJob")
@RequiredArgsConstructor
public class TenantSsoSyncJob {
    private final ITenantSsoConfigService cfgSvc;
    private final ITenantSsoSyncService syncSvc;

    public ExecuteResult jobExecute(JobArgs args) {
        List<SysTenantSsoConfigVo> all = cfgSvc.listAllEnabled();
        for (SysTenantSsoConfigVo cfg : all) {
            try {
                syncSvc.sync(cfg.getTenantId(), cfg.getPlatform(), "AUTO");
            } catch (Exception e) {
                SnailJobLog.LOCAL.error("sync failed tenant={} platform={}",
                    cfg.getTenantId(), cfg.getPlatform(), e);
            }
        }
        return ExecuteResult.success();
    }
}
```

**Step 2：** 在 SnailJob 后台控制台配置任务：
- 任务名 `tenantSsoSyncJob`
- Cron `0 0 2 * * ?`
- 路由策略：一致性哈希

**Step 3：** Commit。

### Task 7.7：手动同步接口

**Files:**
- Modify: `TenantSsoConfigController.java`

**Step 1：** 新增 `POST /system/tenant/sso/sync?platform=xxx`，`@SaCheckPermission("tenant:sso:sync")`，异步线程执行：
```java
@PostMapping("/sync")
public R<Long> sync(@RequestParam String platform) {
    String tenantId = TenantHelper.getTenantId();
    // 异步触发
    CompletableFuture.runAsync(() ->
        syncSvc.sync(tenantId, platform, "MANUAL"));
    return R.ok(null, "已提交同步任务");
}
```

**Step 2：** `GET /system/tenant/sso/logs?platform=xxx&page=&size=` 返回分页同步日志。

**Step 3：** Commit。

---

## Phase 8 · 前端租户解析 + 动态路由

### Task 8.1：`web/src/utils/tenant.ts`

**Files:**
- Create: `web/src/utils/tenant.ts`
- Create: `web/src/utils/__tests__/tenant.spec.ts`

**Step 1：** 完整代码：
```ts
const HOST_RE = /^admin-([a-z0-9]+)\./

export function resolveTenantCode(): string {
  const host = window.location.hostname
  const m = host.match(HOST_RE)
  if (m) return m[1]
  return localStorage.getItem('tenantCodeOverride')
      ?? import.meta.env.VITE_DEV_TENANT_CODE
      ?? 'root'
}

const tenantViews = import.meta.glob('/src/views/tenant/*/*.vue')

export function loadTenantView(code: string, page: 'login' | 'dashboard') {
  const specific = `/src/views/tenant/${code}/${page}.vue`
  const fallback = `/src/views/tenant/root/${page}.vue`
  return tenantViews[specific] ?? tenantViews[fallback]
}
```

**Step 2：** Vitest：
```ts
import { describe, it, expect, beforeEach } from 'vitest'
import { resolveTenantCode } from '../tenant'

describe('resolveTenantCode', () => {
  beforeEach(() => { localStorage.clear() })

  it('parses admin-acme.sparkone.com → acme', () => {
    vi.stubGlobal('window', { location: { hostname: 'admin-acme.sparkone.com' }})
    expect(resolveTenantCode()).toBe('acme')
  })

  it('parses admin-acme.lvh.me → acme', () => {
    vi.stubGlobal('window', { location: { hostname: 'admin-acme.lvh.me' }})
    expect(resolveTenantCode()).toBe('acme')
  })

  it('falls back to localStorage on localhost', () => {
    vi.stubGlobal('window', { location: { hostname: 'localhost' }})
    localStorage.setItem('tenantCodeOverride', 'beta')
    expect(resolveTenantCode()).toBe('beta')
  })

  it('defaults to root', () => {
    vi.stubGlobal('window', { location: { hostname: '127.0.0.1' }})
    expect(resolveTenantCode()).toBe('root')
  })
})
```

**Step 3：** 跑测试。
```bash
cd web && pnpm vitest run src/utils/__tests__/tenant.spec.ts
```
**Expected：** 4 tests passed

**Step 4：** Commit。
```bash
git add web/src/utils/tenant.ts web/src/utils/__tests__/
git commit -m "feat(web): tenant code resolver + view loader"
```

### Task 8.2：路由改造

**Files:**
- Modify: `web/src/router/index.ts`
- Modify: 入口启动代码（例如 `web/src/main.ts` 或 `web/src/permission.ts`）

**Step 1：** 在路由定义处用 `loadTenantView(tenantCode, 'login')`。

**Step 2：** 启动前拉 brand：
```ts
// main.ts
import { resolveTenantCode } from '@/utils/tenant'
import { useTenantStore } from '@/stores/tenant'
const code = resolveTenantCode()
app.config.globalProperties.$tenantCode = code
await useTenantStore().loadBrand(code)   // GET /api/tenant/brand，写入 store
```

**Step 3：** 新增 `web/src/stores/tenant.ts` Pinia store 存 brand 数据。

**Step 4：** 手测：启动 dev server，访问 `http://admin-root.lvh.me:5173/login`，应看到 `root/login.vue` 渲染 + network 里 `/api/tenant/brand` 被调 + 请求头带 `X-Tenant-Code: root`（Vite proxy 里配）。

**Step 5：** Commit。

### Task 8.3：Vite 代理注入 header（dev）

**Files:**
- Modify: `web/vite.config.ts`

**Step 1：** 代理 `/api` → 后端，在 `configure` 钩子里从 `req.headers.host` 解析子域名 → 注入 `X-Tenant-Code`。

**Step 2：** 手测 + commit。

---

## Phase 9 · 兜底登录页

### Task 9.1：`_shared/SsoButtons.vue`

**Files:**
- Create: `web/src/views/tenant/_shared/SsoButtons.vue`

**Step 1：** Props: `platforms: string[]`。为每个 platform 渲染一个按钮，点击走 `GET /api/auth/social/authorize?platform=xxx`，拿到 `authorizeUrl` 后 `window.location=authorizeUrl`。

**Step 2：** 图标：用 Element Plus Icon 或自建 SVG，三个平台各一个。

**Step 3：** Commit。

### Task 9.2：`tenant/root/login.vue`

**Files:**
- Create: `web/src/views/tenant/root/login.vue`

**Step 1：** 模板结构：
```vue
<template>
  <div class="login-shell">
    <header>
      <img :src="brand.logoUrl" :alt="brand.brandName" />
      <h1>{{ brand.brandName || brand.companyName }}</h1>
    </header>
    <main>
      <LoginForm v-if="['PASSWORD_ONLY','BOTH'].includes(brand.loginMode)"
                 @submit="handlePwdLogin"/>
      <SsoButtons v-if="['SSO_ONLY','BOTH'].includes(brand.loginMode)"
                  :platforms="brand.ssoPlatforms"/>
      <p v-if="brand.loginMode==='SSO_ONLY' && brand.ssoPlatforms.length===0">
        请从工作台打开
      </p>
    </main>
    <footer>{{ brand.copyright || '' }}</footer>
  </div>
</template>
```

**Step 2：** `handlePwdLogin` 调 `POST /api/auth/login { ..., tenantCode }` → 写 token → router.push('/dashboard')。

**Step 3：** 样式：参考当前 `web/src/views/login.vue` 的 UI，抽通用样式变量到 `tokens.css`。

**Step 4：** 手测 4 种 loginMode × 有/无 SSO 矩阵（改 mock brand 数据试）。

**Step 5：** Commit。

### Task 9.3：`auth/SsoCallback.vue` 与 `SilentLogin.vue`

**Files:**
- Create: `web/src/views/auth/SsoCallback.vue`
- Create: `web/src/views/auth/SilentLogin.vue`

**Step 1：** `SsoCallback.vue`：读 URL `code + state` → POST `/auth/social/callback` → 成功 router.replace('/dashboard')，失败 router.replace(`/login?err=<msg>`)。

**Step 2：** `SilentLogin.vue`：读 URL platform → 引入对应 JS-SDK（dingtalk / wecom / feishu）→ 调 SDK 拿 code → POST `/auth/social/silent-login` → 成功 router.replace('/dashboard')，失败同上。

**Step 3：** Commit。

---

## Phase 10 · 兜底 Dashboard

### Task 10.1：后端 `DashboardOverviewController` + Service

**Files:**
- Create: `sparkone-admin/src/main/java/org/dromara/web/controller/DashboardOverviewController.java`
- Create: `sparkone-admin/src/main/java/org/dromara/web/service/DashboardOverviewService.java`
- Create: `.../domain/vo/DashboardOverviewVo.java`

**Step 1：** VO 字段：
```java
Long activeUserCount;    // sys_user where login_date > now-7d
List<ActivityHeatCell> userActivityHeatmap;  // 小时 × 星期
// 原设计中的业务统计项（应用数、考试数、对话数及趋势）已随业务模块删除
```

**Step 2：** Service 查询全部带 `tenant_id`（走 MP 多租户）。

**Step 3：** Controller：`GET /dashboard/overview`，登录即可。

**Step 4：** Commit。

### Task 10.2：`tenant/root/dashboard.vue`

**Files:**
- Create: `web/src/views/tenant/root/dashboard.vue`

**Step 1：** 布局：
- 顶部欢迎区（brand + username）
- KPI 卡片：activeUserCount 及其他系统级统计（以代码实际实现为准）
- ECharts：heatmap

**Step 2：** 复用 `web/src/components/` 里现有的卡片/chart 包装组件（若有）。

**Step 3：** 启动页面验证。

**Step 4：** Commit。

---

## Phase 11 · 后台 SSO 管理界面

### Task 11.1：租户列表页新增列

**Files:**
- Modify: `web/src/views/system/tenant/index.vue`

**Step 1：** 在 el-table 加列：`tenant_code`(可 inline-edit)、`login_mode`(下拉)、`logo_url`(上传)、`brand_name`。

**Step 2：** 行操作加按钮 `[第三方登录]` → `router.push({ path: '/system/tenant/sso', query: { tenantId }})`.

**Step 3：** Commit。

### Task 11.2：SSO 配置页

**Files:**
- Create: `web/src/views/system/tenant/sso.vue`
- Modify: `web/src/router/index.ts`（注册 `/system/tenant/sso`）

**Step 1：** 三个 Tab（钉钉/企微/飞书），每个 Tab 一个 el-form：字段对应 `SysTenantSsoConfigBo`。

**Step 2：** 头部操作按钮 `[立即同步]` + `[同步日志]`。
- 同步：弹框选平台 → POST `/system/tenant/sso/sync` → 5s 轮询 `/logs`
- 日志：抽屉展示 20 条

**Step 3：** `is_dept_master` 开关：前端加提示"每租户只能有一个架构权威源"，切换时提示其他 Tab 的此开关将被关闭。

**Step 4：** Commit。

---

## Phase 12 · Nginx 配置

### Task 12.1：Nginx 模板

**Files:**
- Create: `deploy/nginx/sparkone-tenant.conf.template`

**Step 1：** 用 `map` 指令（避开 `if`）：
```nginx
map $host $tenant_code {
    default                                 "";
    "~^admin-([a-z0-9]+)\.sparkone\.(com|local)$"  $1;
    "~^([a-z0-9]+)\.sparkone\.(com|local)$"        $1;
}

map $host $app_type {
    default                                 "";
    "~^admin-.*"                            "admin";
    "~^.*"                                  "user";
}

server {
    listen 443 ssl http2;
    server_name *.sparkone.com *.sparkone.local;

    ssl_certificate     /etc/nginx/certs/sparkone_wildcard.pem;
    ssl_certificate_key /etc/nginx/certs/sparkone_wildcard.key;

    proxy_set_header X-Tenant-Code "";   # 先清掉客户端头

    location / {
        root /var/www/$app_type;   # 需用 try_files 按 app 分发
        try_files $uri $uri/ /index.html;
    }

    location /api/ {
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Tenant-Code $tenant_code;
        proxy_pass http://sparkone-admin-upstream;
    }
}
```

**Step 2：** 部署说明文档 `deploy/nginx/README.md` 写 lvh.me 本地联调步骤（原计划产出，mystery 未收录）。

**Step 3：** `nginx -t` 在有 Nginx 的开发机验证。

**Step 4：** Commit。

---

## Phase 13 · 联调与清单验收

### Task 13.1：端到端联调脚本

**Files:**
- Create: `docs/plans/2026-04-17-tenant-branding-e2e-checklist.md`

**Step 1：** 逐项勾选：
- [ ] 本地 `admin-root.lvh.me` → 渲染 `root/login.vue` + 请求头带 `X-Tenant-Code: root`
- [ ] 后端 `/api/tenant/brand` 返回 root 的数据
- [ ] 密码登录 root 租户 admin/admin123 成功 → 进 `root/dashboard.vue`
- [ ] 创建租户 acme + `tenant_code=acme`
- [ ] `admin-acme.lvh.me` 渲染默认登录页（未写 acme 目录，走 root 兜底）
- [ ] 新建 `views/tenant/acme/login.vue`（改个颜色）→ 页面生效
- [ ] 录入钉钉 SSO 配置（dev 凭证）→ brand 响应 `ssoPlatforms` 含 dingtalk
- [ ] 登录页显示钉钉扫码按钮
- [ ] `[立即同步]` 触发，`sys_user` 出现新用户，`sys_dept` 有 `sso_source=dingtalk` 的部门
- [ ] 新增用户用钉钉扫码可登录
- [ ] 未绑定 sys_user 的钉钉账号登录 → 报"未授权"
- [ ] 部门重命名后再次同步，旧 `sso_source=dingtalk` 的部门全被替换

**Step 2：** 每个打钩，不通过的记 issue。

**Step 3：** Commit checklist 文件。

### Task 13.2：Release 文档

**Files:**
- Create: `docs/plans/2026-04-17-tenant-branding-release-notes.md`

记录：
- 所需 SQL（列 Task 1.1 与 Phase 5.2 的两个 sql 文件路径）
- 所需环境变量（`sparkone.social.state-secret`）
- Nginx 模板路径
- SnailJob 控制台手工配置项（cron）
- lvh.me 用法

---

## 执行顺序建议

依赖关系（必须按序执行）：

```
Phase 1 (DB) ─→ Phase 2 (实体) ─→ Phase 3 (Filter) ─┬→ Phase 4 (密码登录)
                                                    ├→ Phase 5 (SSO 配置 CRUD) ─→ Phase 6 (SSO 登录) ─→ Phase 7 (同步)
                                                    └→ Phase 8 (前端路由) ─→ Phase 9 (登录页) ─→ Phase 10 (Dashboard) ─→ Phase 11 (SSO UI)
                                                                                                                        ↓
                                                                                                                      Phase 12 (Nginx) ─→ Phase 13 (联调)
```

Phase 4、5/6/7 和 8/9/10/11 可以并行分配给不同人/session。Phase 12 最后合入联调。

---

## YAGNI 提醒

本计划**不包含**：
- 用户端 `user-ui` 登录页定制
- 自定义域名绑定（客户自有域名 CNAME）
- 自助注册 / MFA
- 部门结构反向同步（SparkOne → 平台）
- 多平台凭证分层

这些如果实施过程中被要求加，停下来让用户确认再动。
