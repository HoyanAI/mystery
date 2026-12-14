# 2026-12-14 | framework | 品牌菜单和权限受套餐约束

- 作者：Codex（wsy 分支，待核对）
- 模块：sparkone-system
- 影响路径：`mapper/system/SysMenuMapper.xml`、`SysMenuPackageScopeTest.java`
- 关键词：BUG-001、X-API-12、sys_tenant_package、gs_customer

## 背景与改动
- B12 和 B13 迁移给已有客户角色补了报告、汇总与申诉菜单。旧套餐仍只有客户门户，登录时却已拿到三个页面和六个新增权限。
- 原查询只看角色授权。现在品牌账号的路由、菜单列表、用户权限与角色权限都按角色归属的品牌套餐过滤。默认租户员工继续使用原角色权限。

## 选择依据
- 部署手册 §8 要求保留角色授权，后续只需勾选套餐并重新登录。查询时取交集才能保留尚未开通的授权关系。
- 套餐菜单编号以逗号分隔，保存时会带空格。拆分后按完整编号匹配，避免短编号命中长编号。

## 验证与边界
- `SysMenuPackageScopeTest` 检查 MyBatis 展开并经租户拦截器处理的四条 SQL。真实 PostgreSQL 和登录前后的结果以 X-API-12 复测为准。
- 本次不改迁移脚本和会话刷新方式。套餐变更后需要重新登录才能刷新登录权限。
- [x] 已同步 `docs/ARCHITECTURE.md` 的租户条目。
