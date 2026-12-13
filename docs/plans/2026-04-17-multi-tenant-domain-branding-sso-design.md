# 多租户域名品牌化 + 第三方登录集成设计

**日期**：2026-04-17
**状态**：设计已确认，待实施
**范围**：仅管理端（`web/`）；用户端（`user-ui/`）本期不动

---

## 一、背景与目标

SparkOne 当前多租户形态下，登录页需要用户手动选择租户，管理端所有租户共用同一套登录页和 Dashboard，没有品牌化能力。第三方登录（钉钉、企微、飞书）凭证是全局一份，无法按租户切分。

本设计要解决：

1. 每个租户分配独立子域名，访问登录页不再需要选租户
2. 支持每个租户**按需定制**管理端登录页与 Dashboard（Vue 源码级定制）
3. 租户可配置各自的企业微信 / 飞书 / 钉钉应用凭证，启用三方登录与通讯录同步
4. 支持"浏览器登录页扫码"和"平台工作台内免登"两种 UX
5. 每个租户可配置登录方式：`仅密码` / `仅三方` / `都允许`

## 二、总体架构

### 2.1 部署拓扑

主域：`sparkone.com`（示例）。Nginx 配泛域名 `*.sparkone.com` 指向同一集群。

每个租户按 `tenant_code` 分配两个子域名：

| 子域名 | 用途 | 静态资源 |
|---|---|---|
| `<code>.sparkone.com` | 用户端（本期不动） | `user-ui` 构建产物 |
| `admin-<code>.sparkone.com` | 管理端（定制化） | `web` 构建产物 |

**所有租户必须配 `tenant_code`**，平台超管租户（`tenant_id=000000`）分配 `tenant_code=root`。

### 2.2 请求流

```
浏览器 admin-acme.sparkone.com
  ↓ Nginx：正则捕获子域名 → 注入 X-Tenant-Code: acme（并清洗客户端伪造头）
Spring Boot
  ├─ TenantResolveFilter 读 X-Tenant-Code → 查 sys_tenant → 放入 TenantHelper 上下文
  └─ 原有 Sa-Token / MyBatis-Plus 多租户链路保持
前端 web/
  ├─ 启动时 resolveTenantCode() 解析 hostname → 得 acme
  ├─ GET /api/tenant/brand 拉品牌配置（logoUrl / brandName / loginMode / ssoPlatforms）
  ├─ 路由器按 tenantCode 选 views/tenant/acme/login.vue（无则 views/tenant/root/login.vue）
  └─ 登录成功 → 路由到 views/tenant/acme/dashboard.vue（无则 root 兜底）
```

### 2.3 本地开发兜底

| 场景 | 方案 |
|---|---|
| 开发机零折腾 | 访问 `http://admin-acme.lvh.me:5173`（lvh.me 是公共通配 DNS，解析到 127.0.0.1） |
| 需真实多租户演示 | hosts 文件 + Nginx `sparkone.com\|sparkone.local` 双支持 |
| Postman/Apifox 测接口 | `spring.profiles.active=dev` 时后端回落 URL 参数 `?tenant=acme` 或 `X-Tenant-Code` 手动传 |
| Vite dev 默认租户 | `.env.local` 配 `VITE_DEV_TENANT_CODE=root`，或 `localStorage.tenantCodeOverride` 手动切 |

生产环境严格走子域名，拿不到 `tenant_code` 直接 401。

---

## 三、数据库变更

### 3.1 `sys_tenant` 新增字段

```sql
ALTER TABLE sys_tenant
  ADD COLUMN tenant_code   VARCHAR(32)  NULL COMMENT '租户短代码（子域名前缀，全小写字母数字）' AFTER tenant_id,
  ADD COLUMN login_mode    VARCHAR(16)  NOT NULL DEFAULT 'BOTH' COMMENT '登录方式 PASSWORD_ONLY/SSO_ONLY/BOTH' AFTER tenant_code,
  ADD COLUMN logo_url      VARCHAR(500) NULL COMMENT '租户 logo（登录页、顶栏显示）' AFTER login_mode,
  ADD COLUMN brand_name    VARCHAR(100) NULL COMMENT '品牌名称（登录页标题，空则用 companyName）' AFTER logo_url,
  ADD UNIQUE KEY uk_tenant_code (tenant_code);

-- 平台超管租户回填
UPDATE sys_tenant SET tenant_code = 'root'
 WHERE tenant_id = '000000' AND (tenant_code IS NULL OR tenant_code = '');
```

### 3.2 `sys_dept` 新增字段（支持同步来源标记）

```sql
ALTER TABLE sys_dept
  ADD COLUMN sso_source       VARCHAR(32)  NULL COMMENT '同步来源 dingtalk/wecom/feishu，NULL 表示手工创建',
  ADD COLUMN sso_external_id  VARCHAR(100) NULL COMMENT '平台方部门 ID',
  ADD KEY idx_sso (sso_source, sso_external_id);
```

### 3.3 租户级 SSO 凭证配置表

```sql
CREATE TABLE sys_tenant_sso_config (
  id              BIGINT        NOT NULL PRIMARY KEY COMMENT '主键',
  tenant_id       VARCHAR(20)   NOT NULL COMMENT '租户ID',
  platform        VARCHAR(32)   NOT NULL COMMENT '平台 dingtalk/wecom/feishu',
  app_id          VARCHAR(200)  NULL     COMMENT '应用 AppKey / ClientId',
  app_secret      VARCHAR(500)  NULL     COMMENT '应用 AppSecret（AES 加密存储）',
  corp_id         VARCHAR(200)  NULL     COMMENT '企业 ID（企微/钉钉必填）',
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
```

### 3.4 SSO 同步日志表

```sql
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

**加密说明**：`app_secret` 字段写入/读取走项目已有的 `sparkone-common-encrypt` 的 AES 拦截器（参考 `MybatisEncryptInterceptor`）。

---

## 四、前端定制机制

### 4.1 目录约定

```
web/src/views/tenant/
├── root/                    # 默认实现，80% 租户直接用
│   ├── login.vue           # 生产级登录页模板（按 brand 配置动态渲染）
│   └── dashboard.vue       # 生产级租户概览 Dashboard
├── acme/                    # 租户 acme 的定制版（只覆盖要改的页面）
│   ├── login.vue
│   └── dashboard.vue
├── bluesky/
│   └── login.vue           # 只定制登录页，dashboard 回落 root
└── _shared/                # 所有租户可复用的组件
    ├── SsoButtons.vue      # 三方登录按钮组件
    └── BrandHeader.vue
```

### 4.2 组件选择（`web/src/utils/tenant.ts`）

```ts
export function resolveTenantCode(): string {
  const host = location.hostname
  // 生产：admin-acme.sparkone.com → acme
  const m = host.match(/^admin-([a-z0-9]+)\./)
  if (m) return m[1]
  // dev 兜底
  return localStorage.getItem('tenantCodeOverride')
      || import.meta.env.VITE_DEV_TENANT_CODE
      || 'root'
}

const tenantViews = import.meta.glob('/src/views/tenant/*/*.vue')

export function loadTenantView(code: string, page: 'login' | 'dashboard') {
  const tryPath = `/src/views/tenant/${code}/${page}.vue`
  const fallback = `/src/views/tenant/root/${page}.vue`
  return tenantViews[tryPath] ?? tenantViews[fallback]
}
```

### 4.3 路由改造（`web/src/router/index.ts`）

```ts
const tenantCode = resolveTenantCode()

const routes = [
  { path: '/login', component: loadTenantView(tenantCode, 'login') },
  { path: '/sso-callback', component: () => import('@/views/auth/SsoCallback.vue') },
  { path: '/silent', component: () => import('@/views/auth/SilentLogin.vue') },
  { path: '/', component: Layout, children: [
    { path: 'dashboard', component: loadTenantView(tenantCode, 'dashboard') }
  ]},
  // ... 其他路由保持不变
]
```

### 4.4 兜底页面规格

`root/login.vue` 是**功能完整的登录页模板**，不是占位：
- 顶部：`logoUrl` + `brandName`
- 中部：`loginMode=PASSWORD_ONLY` → 仅账号密码表单；`SSO_ONLY` → 仅三方按钮；`BOTH` → 都显示
- 三方按钮：`<SsoButtons :platforms="brand.ssoPlatforms" />`，按后端返回的启用平台列表渲染

`root/dashboard.vue` 是**生产级租户概览**：
- 顶部欢迎区：品牌名 + 当前用户 + logo
- KPI 卡片行：
  - 活跃用户数（近 7 天 `sys_user.login_date`）
  - 其他系统级统计（以代码实际实现为准）
- 图表（ECharts）：
  - 用户活跃度热力图（小时 × 星期）

> mystery 抽取时已删除原设计中的业务统计项（应用数量、考试统计、对话趋势等），后台首页只保留系统级统计。
- 数据全部自动带 `tenant_id` 过滤

### 4.5 菜单系统

Layout / 侧栏 / 顶栏仍由现有 RBAC 菜单机制（`useUserStore().menus`）统一渲染。租户定制的 `dashboard.vue` **只定制内容区**，不重造导航，避免每个租户都得维护菜单树。

### 4.6 新增租户的操作流程

1. 管理员在后台录入 `tenant_code`
2. 开发者（可选）新建 `views/tenant/<code>/`，复制 `root/login.vue`、`root/dashboard.vue`
3. 改样式 / 布局 / 文案
4. dev 端访问 `admin-<code>.lvh.me:5173` 验证
5. 合 PR 走正常 CI/CD

---

## 五、登录流程

### 5.1 入口：品牌配置

前端启动后先调 `GET /api/tenant/brand`（匿名，按 `X-Tenant-Code`）：

```json
{
  "tenantId": "899001",
  "tenantCode": "acme",
  "brandName": "Acme AI 助手",
  "logoUrl": "https://cdn.../acme.png",
  "loginMode": "BOTH",
  "ssoPlatforms": ["dingtalk", "wecom"]
}
```

Redis 缓存 10 分钟，key `tenant:brand:{code}`。

### 5.2 流程 A：账号密码登录

```
POST /api/auth/login
  { "clientId":"...", "grantType":"password",
    "tenantCode":"acme", "username":"zhang", "password":"..." }
```

现有 `AuthController.login()` 基本复用，`LoginBody` 新增 `tenantCode`，`SysLoginService.checkTenant()` 按 `tenant_code` 查 `sys_tenant`。

### 5.3 流程 B：浏览器扫码登录

```
① 用户点登录页"钉钉扫码"按钮
② 前端 GET /api/auth/social/authorize?platform=dingtalk
   → 后端从 sys_tenant_sso_config 取凭证（tenant_id 来自上下文）
   → 用 JustAuth 生成 authorizeUrl（state 内带 tenantCode + platform）
   → 前端 window.location = authorizeUrl
③ 平台回调 https://admin-acme.sparkone.com/sso-callback?code=xxx&state=yyy
④ 前端 /sso-callback 页面 POST /api/auth/social/callback { platform, code, state }
⑤ 后端 JustAuth 换 token → 拿 unionId + mobile
   → 按 mobile 查 sys_user（tenant_id 由上下文锁定）
   → 未找到 → 返回 "未授权访问，请联系管理员添加账号"（D1 策略）
   → 找到 → upsert sys_social → Sa-Token 签发 token
```

### 5.4 流程 C：平台工作台免登

```
① 租户在企微/钉钉/飞书后台配应用，首页地址设为
   https://admin-acme.sparkone.com/silent?platform=dingtalk
② 用户从工作台点应用 → WebView 加载上述地址
③ 前端 /silent 页面：
   - 引入平台 JS-SDK (dd.runtime.permission.requestAuthCode / wx.agentConfig / h5sdk 等)
   - 调 SDK 拿免登 code
   - POST /api/auth/social/silent-login { platform, code }
④ 后端流程同 B 的 ⑤
   - 成功：token 存 localStorage → router.replace('/dashboard')
   - 失败：跳 /login 显示错误提示
```

### 5.5 `loginMode` 行为矩阵

| loginMode | 登录页密码表单 | 三方按钮 | 工作台免登 |
|---|---|---|---|
| `PASSWORD_ONLY` | ✅ | ❌ | ❌（访问 /silent 跳 /login） |
| `SSO_ONLY` | ❌ | ✅ | ✅ |
| `BOTH` | ✅ | ✅ | ✅ |

`SSO_ONLY` 且用户从普通浏览器访问 `/login`：显示三方按钮；若无任何三方启用则提示"请从工作台打开"。

---

## 六、通讯录同步作业

### 6.1 模块位置

新建 `sparkone-modules/sparkone-tenant-sso`（或扩展 `sparkone-system`）：

```
sparkone-tenant-sso/
├── service/
│   ├── TenantSsoConfigService.java       # CRUD sys_tenant_sso_config
│   ├── TenantSsoSyncService.java         # 同步编排
│   └── platform/
│       ├── PlatformUserFetcher.java      # 接口
│       ├── DingTalkUserFetcher.java
│       ├── WeComUserFetcher.java
│       └── FeishuUserFetcher.java
├── job/
│   └── TenantSsoSyncJob.java             # Quartz/SnailJob 入口
└── controller/
    └── TenantSsoConfigController.java
```

### 6.2 调度策略

- **自动**：每日凌晨 2:00（Cron `0 0 2 * * ?`），扫 `sys_tenant_sso_config where sync_enabled=1` 全量
- **手动**：`POST /api/tenant/sso/sync?platform=xxx`，权限 `tenant:sso:sync`
- **防重跑**：Redis 分布式锁 `sso:sync:{tenantId}:{platform}`，TTL 30 min
- **事务粒度**：每个 `(tenant, platform)` 独立事务，互不影响

### 6.3 部门同步（重点）

**原则**：平台是"组织架构权威源"，SparkOne 侧同步过来的部门可删可重建；手工创建的部门保留。

**每租户唯一权威源**：`sys_tenant_sso_config.is_dept_master` 同一租户最多一个为 `1`。应用层在更新 SSO 配置时校验。

**流程**（以钉钉为例，仅当 `is_dept_master=1` 时才执行部门同步）：

```
[1] 拉平台最新部门树（dept 列表 + 父子关系 + external_id）
[2] DELETE FROM sys_dept
    WHERE tenant_id = :tid AND sso_source = 'dingtalk'
    （只删本平台同步过的，手工建的 sso_source IS NULL 保留）
[3] 按平台树自上而下 INSERT 新 sys_dept，记录 external_id → new_dept_id 映射表
[4] 拉平台用户列表
    FOR EACH user:
      按 mobile 查 sys_user WHERE tenant_id = :tid
      若找到：
        更新 nickName / avatar，dept_id = 映射表[user.dept_external_id]
        upsert sys_social (user_id, source='dingtalk', open_id=user.userid, union_id=user.unionid)
      若未找到：
        INSERT sys_user (tenant_id, user_name=<tenant_code>_<mobile>,
                         phonenumber=mobile, nick_name, dept_id=映射, status=0,
                         password=<随机不可登录>)
        upsert sys_social
        created_count++
[5] 遗弃用户：本次同步未返回的 platform-bound 用户 → status=1（停用），不物理删除
[6] 写 sys_tenant_sso_sync_log
```

### 6.4 降级处理

- **手机号缺失**：平台权限不足不返回 mobile → 记 warn，跳过该用户（`failed_count++` 但不中断整个同步）
- **平台 API 限流**：遇到限流错误 → 退避重试 3 次（间隔 2s / 5s / 10s），仍失败则整租户同步置为 `FAILED`
- **部分失败**：有用户成功有用户失败 → `status=PARTIAL`，日志记 `error_message`

---

## 七、后台管理界面

### 7.1 租户列表页改造

`web/src/views/system/tenant/index.vue`：

- 新增列：`tenant_code`（可编辑，唯一校验）、`登录方式`（下拉 PASSWORD_ONLY/SSO_ONLY/BOTH）、`Logo`（上传到对象存储）、`品牌名称`
- 行操作新增按钮：`[第三方登录配置]` → 跳转 SSO 配置页，URL `/system/tenant/sso?tenantId=xxx`

### 7.2 租户 SSO 配置页

新建 `web/src/views/system/tenant/sso.vue`：

- Tab：`钉钉` / `企业微信` / `飞书`
- 每个 Tab 表单字段：
  - `corp_id` / `app_id` / `app_secret` / `agent_id` / `redirect_uri`
  - 开关：`是否同步通讯录` / `是否允许登录` / `是否为部门架构权威源`（同租户互斥）
- 顶部操作：
  - `[立即同步]`：选平台 → 异步触发 → 前端轮询同步日志展示进度
  - `[同步日志]`：抽屉展示最近 20 条日志（成功/失败/耗时/计数）

### 7.3 开发指引

新建 `web/src/views/tenant/README.md`：

> 新增租户定制流程：
> 1. 在后台创建租户并录入 `tenant_code`
> 2. `cp -r web/src/views/tenant/root web/src/views/tenant/<code>`
> 3. 修改 `login.vue` / `dashboard.vue`
> 4. dev 验证：`pnpm dev` 后访问 `http://admin-<code>.lvh.me:5173`
> 5. 提 PR 合入

---

## 八、接口清单

| 方法 | 路径 | 用途 | 鉴权 |
|---|---|---|---|
| GET | `/api/tenant/brand` | 按 `X-Tenant-Code` 返回品牌/登录配置 | 匿名 |
| GET | `/api/auth/social/authorize` | 生成 OAuth authorizeUrl | 匿名 |
| POST | `/api/auth/social/callback` | 扫码登录回调换 token | 匿名 |
| POST | `/api/auth/social/silent-login` | 工作台免登 | 匿名 |
| GET | `/api/tenant/sso/config` | 查看 SSO 配置 | `tenant:sso:query` |
| PUT | `/api/tenant/sso/config` | 更新 SSO 配置 | `tenant:sso:edit` |
| POST | `/api/tenant/sso/sync` | 手动触发同步 | `tenant:sso:sync` |
| GET | `/api/tenant/sso/sync/logs` | 同步日志列表 | `tenant:sso:query` |
| GET | `/api/dashboard/overview` | Dashboard 聚合数据 | 登录即可 |

---

## 九、Nginx 示例配置

```nginx
# 泛域名 server block
server {
    listen 443 ssl http2;
    server_name *.sparkone.com;

    ssl_certificate     /etc/nginx/certs/sparkone_wildcard.pem;
    ssl_certificate_key /etc/nginx/certs/sparkone_wildcard.key;

    # 1. 剥离客户端伪造的 X-Tenant-Code
    proxy_set_header X-Tenant-Code "";

    # 2. 正则解析子域名 → tenant_code
    set $tenant_code "";
    if ($host ~* "^admin-([a-z0-9]+)\.sparkone\.com$") {
        set $tenant_code $1;
        set $app "admin";
    }
    if ($host ~* "^([a-z0-9]+)\.sparkone\.com$") {
        set $tenant_code $1;
        set $app "user";
    }

    # 3. 静态资源分流
    location / {
        if ($app = "admin") { root /var/www/web; try_files $uri $uri/ /index.html; }
        if ($app = "user")  { root /var/www/user-ui; try_files $uri $uri/ /index.html; }
    }

    # 4. API 反代 + Header 注入
    location /api/ {
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Tenant-Code $tenant_code;
        proxy_pass http://sparkone-admin-upstream;
    }
}
```

---

## 十、改动清单

### 数据库

- `sys_tenant`：+4 字段（`tenant_code` / `login_mode` / `logo_url` / `brand_name`）
- `sys_dept`：+2 字段（`sso_source` / `sso_external_id`）
- 新建 `sys_tenant_sso_config`、`sys_tenant_sso_sync_log`
- `sys_tenant` 超管租户 `tenant_code='root'` 回填

### 后端

- 新增：`TenantResolveFilter`、`TenantBrandController/Service`、`TenantSsoConfigController/Service`、`TenantSsoSyncService`、三个 `PlatformUserFetcher`、`DashboardOverviewController/Service`、`TenantSsoSyncJob`
- 修改：`AuthController.login()` 支持 `tenantCode` 参数、`SocialAuthStrategy` 从 `sys_tenant_sso_config` 读凭证、扩展 `SocialUtils` 支持飞书 `AuthLarkRequest`

### 前端

- 新增目录：`web/src/views/tenant/{root, _shared, ...}`
- 新增页面：
  - `web/src/views/tenant/root/login.vue`（兜底登录页模板）
  - `web/src/views/tenant/root/dashboard.vue`（兜底租户概览）
  - `web/src/views/system/tenant/sso.vue`（SSO 配置页）
  - `web/src/views/auth/SsoCallback.vue` / `SilentLogin.vue`
- 新增工具：`web/src/utils/tenant.ts`
- 修改：`web/src/views/system/tenant/index.vue`（列 + 行操作）、`web/src/router/index.ts`（动态 component）

### 运维

- Nginx 泛域名配置 + wildcard SSL 证书
- 定时任务：SnailJob/Quartz 注册 `TenantSsoSyncJob`（每日 2:00）

---

## 十一、YAGNI 清单（本期不做）

- 用户端（`user-ui`）登录页定制 —— 用户端维持现状
- 自定义域名绑定（`admin.acme-corp.com` 这类租户自有域名）—— 后续需求再加，`sys_tenant.domain` 字段已预留
- 多平台凭证分层（平台默认凭证 + 租户覆盖）—— 先直接"每租户一套"
- 部门结构双向同步（SparkOne → 平台）—— 只做单向
- 用户自助注册（D2 策略）—— 严格走 D1："未授权则拒绝"
- 多因素认证（MFA）—— 不在本期范围
