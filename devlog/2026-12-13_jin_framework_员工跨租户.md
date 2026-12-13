# 2026-12-13 | framework | 内部员工跨租户切换（B1）

- 作者：jin
- 模块：framework
- 影响路径：`sparkone-common-tenant` 的 `TenantHelper`、`TenantResolveFilter`、`TenantSpringCacheManager`；`SaPermissionImpl`；`AuthController` 的租户列表；`TenantSsoSyncServiceImpl`；`web` 侧边栏租户切换器；迁移 `V20261213.0101`
- 关键词：`system:tenant:switch`、`X-Tenant-Dynamic`、`canSwitchTenant`、`pushDynamic`、`isValidTenantId`、菜单 2104

## 背景与改了什么
- 06 方案 2.1：员工都在默认租户 `000000`，持有 `system:tenant:switch` 的可以用请求头切换到品牌租户，权限仍取自默认租户的角色。以前只有超管能切。
- 同批修了 C2（`TenantHelper.dynamic` 结束时清掉请求级动态租户）、C6（权限回查只对 `sys_user:` 生效）、C7（无租户时缓存名不再拼 `null:`）。

## 为什么选这个方案
- 切换判断只有一处 `TenantHelper.canSwitchTenant`，过滤器和 `/auth/tenant/list` 共用。最初只改了过滤器，审查发现租户列表接口只对超管返回全部租户，生产环境根域名配在默认租户上时员工的切换器会只剩一个租户。
- 切换按钮挂在根节点（菜单 2104）：按钮不生成路由，挂在租户管理下会把一个打不开的目录带进员工侧边栏。

## 踩坑与代码外的约定
- **`X-Tenant-Dynamic` 的值会拼进 SQL**：JSqlParser 5.2 的 `StringValue` 不转义单引号（已实测）。以前只有超管能用，放开给员工后必须校验，现在只接受 `^[0-9A-Za-z_-]{1,20}$`。
- 长代码块切租户用 `pushDynamic`/`restoreDynamic`，不要用 `setDynamic` + `clearDynamic`（会清掉请求级租户，还会删 Redis 全局切换键）。
- 切换权限来自登录时的权限快照，收回权限要等令牌失效，与系统其他权限码一致。
- 顶栏的租户下拉框从未加载过数据（原有问题），保持只对超管显示；员工用侧边栏的切换器。
- 密码错误计数键看似不含租户，但在 `TenantHelper.dynamic` 里执行，Redis 前缀会加上租户，不串；真正共享的是短信验证码，B2 加访问员短信登录时处理（C8）。

## 同步核对
- [x] 已核对 `docs/ARCHITECTURE.md`：系统管理、租户两行已更新
