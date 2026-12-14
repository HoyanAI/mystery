# 2026-12-14 | framework | 切换品牌后保留本人身份与菜单

- 作者：Codex（wsy 分支，待核对）
- 模块：sparkone-system
- 影响路径：`SysUserController.getInfo`、`SysMenuController.getRouters`、`LoginTenantScopeTest`
- 关键词：BUG-002、X-API-01、X-UI-01、TenantHelper.dynamic

## 现象与原因
- 有切换权的普通员工选中品牌后，门店列表正确，本人档案却返回业务码 500，页面跳回登录。单独查询个人路由也返回空列表。
- 原实现仅对超管读取本人资料时忽略租户。普通员工资料和菜单关联的角色都在默认租户，按所选品牌过滤会查不到。

## 修复与边界
- 按账号方案 §2.1，两个入口只在查当前登录用户的资料、角色或菜单树时使用登录租户。调用结束自动还原请求的品牌，业务查询继续按品牌隔离。
- 继续执行租户过滤和 BUG-001 的套餐限制。角色和按钮权限沿用会话授权，不改按指定编号查询其他用户的接口。

## 验证
- `LoginTenantScopeTest.readsProfileAndRoutesInLoginTenantThenRestoresBrand` 覆盖两个切换目标和同租户对照。原版两个跨品牌样本均出现 500 与空路由，修复后通过。
- 单测模拟服务层，真实 SQL、菜单及页面切换由 X-API-01、X-UI-01 复测。
- [x] 已同步 `docs/ARCHITECTURE.md` 租户条目。
