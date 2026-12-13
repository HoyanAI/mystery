# 多租户域名品牌化 — 部署与运维指引

> 配套计划：`docs/plans/2026-04-17-multi-tenant-domain-branding-sso-plan.md`
> 适用于管理端（`web/`）+ 用户端（`user-ui/`）的多租户子域名访问部署。

---

## 一、域名约定

| 端 | 规则 | 示例（本地） | 示例（生产） |
|---|---|---|---|
| 管理端 | `admin-<code>.<base>` | `admin-root.lvh.me:3000` | `admin-root.sparkone.com` |
| 用户端 | `<code>.<base>` | `root.lvh.me:4000` | `root.sparkone.com` |

- `<code>` 来自数据库 `sys_tenant.tenant_code`，仅允许小写字母和数字（2~32 位）。
- `<base>` 是部署方可选的基础域名；代码里**没有硬编码** `lvh.me` / `sparkone.com`，由 Nginx/DNS/环境变量控制。
- 管理端的 `admin-` 前缀是硬约定（正则写死），**不要**把管理端搬到无前缀子域。

---

## 二、本地开发

### 2.1 前置

- `lvh.me` 是公共通配 DNS，所有 `*.lvh.me` 都自动解析到 `127.0.0.1`，不需要改 hosts。
- 如果局域网屏蔽了 DNS 查询，改用 `*.sparkone.local`：在本机 `C:\Windows\System32\drivers\etc\hosts` 添加
  ```
  127.0.0.1 root.sparkone.local admin-root.sparkone.local
  127.0.0.1 acme.sparkone.local admin-acme.sparkone.local
  ```

### 2.2 启动

```bash
# 1. 后端
mvn -pl sparkone-admin -am spring-boot:run   # 8084

# 2. 管理端
cd web && pnpm dev                            # 3000

# 3. 用户端
cd user-ui && pnpm dev                        # 4000
```

### 2.3 访问

- 管理端 root 租户：`http://admin-root.lvh.me:3000/`
- 用户端 root 租户：`http://root.lvh.me:4000/`
- 新建租户 `acme` 后：`http://admin-acme.lvh.me:3000/` / `http://acme.lvh.me:4000/`

### 2.4 本地调试小技巧

- **浏览器 override 租户**（不改 hosts 用 `localhost:3000` 调试管理端）：
  DevTools Console → `localStorage.setItem('tenantCodeOverride', 'root')` → 刷新。
- **多租户数据隔离验证**：用不同浏览器 profile 或隐身窗口分别打开 `root.lvh.me` 和 `acme.lvh.me`，token 独立、数据独立。
- **查请求头是否注入成功**：DevTools Network → `/api/...` → Request Headers 应有 `X-Tenant-Code: <code>`。没有就说明域名没匹配上正则（用户端要求域名段数 ≥ 3）。

---

## 三、切换到自己的生产域名

假设要从 `lvh.me` / `sparkone.com` 迁到 `your-biz.cn`：

### 3.1 基础设施（运维）

1. **DNS 泛域名解析**：`*.your-biz.cn A <负载均衡器 IP>`（或 CNAME 到 LB）
2. **通配 SSL 证书**：申请 `*.your-biz.cn` 证书（Let's Encrypt DNS-01 / 商业 CA 均可），部署到 Nginx
3. **Nginx 配置**：编辑 `deploy/nginx/tenant-wildcard.example.conf`，把
   ```nginx
   "~^admin-([a-z0-9]+)\.sparkone\.(com|local)$"  $1;
   "~^([a-z0-9]+)\.sparkone\.(com|local)$"        $1;
   ```
   改成
   ```nginx
   "~^admin-([a-z0-9]+)\.your-biz\.cn$"  $1;
   "~^([a-z0-9]+)\.your-biz\.cn$"        $1;
   ```
   以及 `server_name`、`ssl_certificate` 路径对应更新。

### 3.2 后端配置

只需要改 `application-prod.yml` 中的域名白名单（如果有）：
- CORS `allowed-origins`（如果开启了跨域限制）
- Sa-Token cookie `domain`（如果设置了固定域名）
- 邮件/短信模板里的跳转链接
- `sparkone.social.state-secret`（与域名无关，但生产务必换成强随机值）

**代码 0 改动**：租户解析正则 `^admin-([a-z0-9]+)\.` / `^([a-z0-9]+)\.` 是域名无关的。

### 3.3 前端配置

- `web/.env.production` / `user-ui/.env.production`：
  - 如果使用 Vite preview 测试，添加 `VITE_ALLOWED_HOSTS=.your-biz.cn`
  - 生产用 Nginx 静态托管，Vite dev server 不参与，此项可不设
- **代码 0 改动**：`web/src/utils/tenant.ts` 和 `user-ui/src/utils/tenant.ts` 的正则都是后缀无关的。

### 3.4 数据库

- `sys_tenant.tenant_code` 存短代码（`root`、`acme`），**与域名无关，不用改**。
- `sys_tenant.domain` 字段（若使用）可选存放完整域名，用于登录页按域名筛选租户列表，切换域名需要同步更新此字段。
- `sys_tenant_sso_config.redirect_uri`：**需要按租户 × 平台逐条更新**。例如租户 `acme` 的钉钉回调从 `https://admin-acme.sparkone.com/auth/social/callback` 改为 `https://admin-acme.your-biz.cn/auth/social/callback`。对应的 SQL：
  ```sql
  UPDATE sys_tenant_sso_config
     SET redirect_uri = REPLACE(redirect_uri, 'sparkone.com', 'your-biz.cn')
   WHERE redirect_uri LIKE '%sparkone.com%';
  ```
  **同时**要在钉钉/企微/飞书的管理后台把新的回调 URL 加入白名单，否则 SSO 登录会被对方拒绝。

### 3.5 本地开发允许名单

- 默认放行 `.lvh.me,.sparkone.local`（写在 `vite.config.ts` 里）。
- 如需额外放行（例如团队共享开发域 `.dev.your-biz.cn`）：
  ```
  # web/.env.development 或 user-ui/.env.development
  VITE_ALLOWED_HOSTS=.lvh.me,.sparkone.local,.dev.your-biz.cn
  ```

---

## 四、SSO 回调 URI 维护清单

每次新增租户或切换域名，需要三边同步：

| 项 | 位置 | 操作 |
|---|---|---|
| 1 | 第三方平台后台（钉钉/企微/飞书） | 在应用的"登录回调域名"白名单里加入新租户的 `admin-<code>.<domain>` |
| 2 | 数据库 `sys_tenant_sso_config.redirect_uri` | 插入/更新该租户 × 平台的回调完整 URL |
| 3 | 后端 Redis 缓存 | 如果用 `tenant:brand:<code>` 缓存，租户更新后需 DEL 对应 key（已实现事件触发 evict） |

---

## 五、常见问题

### Q: 访问提示 "Blocked request. This host ... is not allowed"
Vite 5+ 安全限制。检查 `vite.config.ts` 的 `allowedHosts` 是否包含你访问的 host 后缀（带前导 `.` 代表通配子域）。

### Q: 访问提示"无法识别租户"（用户端）
域名段数不足（如直接访问 `lvh.me:4000`），或首段不符合 `^[a-z0-9]+$`。用户端要求 `<code>.<base>.<tld>` 三段及以上。

### Q: 访问提示"租户 xxx 不存在或已停用"
数据库 `sys_tenant` 没有 `tenant_code='xxx'` 的启用记录。新建租户时记得设置 `tenant_code`。

### Q: 请求到后端提示 401 / Tenant context mismatch
已登录的 token 的租户上下文与当前域名的 `X-Tenant-Code` 不一致。这是安全设计，清 localStorage 的 token 重新登录即可。

### Q: 生产环境日志看不到 `X-Tenant-Code` 注入
Nginx 层注入的 header 要确保 `proxy_set_header X-Tenant-Code $tenant_code;` 写在 `location /api/` 里。并且客户端不能直接传这个 header（Nginx 配置里要先 `proxy_set_header X-Tenant-Code "";` 清掉再重设，防止伪造）。

### Q: 通配 SSL 证书怎么办
Let's Encrypt 通配证书需要 DNS-01 验证（HTTP-01 不支持）。用 `certbot --preferred-challenges dns` 或购买商业通配证书。续期建议用 `certbot-dns-<provider>` 插件实现自动续签。
