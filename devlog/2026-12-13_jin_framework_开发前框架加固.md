# 2026-12-13 | framework | 开发神访业务前的框架加固与规范修订

- 作者：jin
- 模块：framework
- 影响路径：`sparkone-common/sparkone-common-redis/.../CacheUtils.java`、`sparkone-common/sparkone-common-encrypt/.../config/`、`sparkone-admin/src/main/resources/application.yml`、`script/ci/check-migration-immutable.sh`、`AGENTS.md`、`CODE_RULES.md`
- 关键词：BASELINE-001、`CacheUtils`、`MYBATIS_ENCRYPT_PASSWORD`、`EncryptorKeyValidator`、`out-of-order`、`migration-guard`、`ignoreTable`

## 背景与改了什么
- 开发神访业务前做了一次框架审查（`docs/框架开发前审查_2026-12-13.md`），先落地不依赖账号方案的几项：修复 5 个既有失败测试、开启字段加密、迁移守卫补版本号检查、修订规范文档。
- 三套账号的方案写在 `docs/mystery/06-账号与租户方案.md`，框架改动尚未实施。

## 为什么选这个方案
- 字段加密：原配置关闭、算法 BASE64，`@EncryptField` 实际明文入库。访问员模块一开始就要存身份证号，等数据入库后再开就得迁移，所以现在开。加了启动校验，避免密钥配错直到第一次写入才报错。
- 迁移脚本命名改为 `V{yyyyMMdd}.{编号2位}{序号2位}__`。没用 `V20261220_j1__` 这类代号：Flyway 版本号不能含字母。
- 没选“生产也开 `out-of-order`”：乱序执行会让各环境的表结构演变顺序不一致，宁可在合入前用守卫拦住。

## 踩坑与代码外的约定
- `CacheUtils` 原先在类加载时取 Bean，测试里谁先触发加载谁决定成败，表现为同一 JVM 内连环 `NoClassDefFoundError`。不要改回静态初始化。
- 字段加密密钥一旦有数据入库就不能换。生产密钥要单独备份；本机开发密钥在 `~/.mystery/dev.properties`。
- Flyway 把 `0101` 和 `101` 视为同一版本，编号和序号必须补零到两位，守卫会拦重复。
- 无租户时 `ignoreTable` 全部放行，在 06 方案的兜底实施前只能靠人遵守“访问员接口必须带本人条件”。
- 口头决定：神访只建 `sparkone-gs` 一个模块，前缀 `gs`；客户账号放 `sys_user`；员工零版可切换所有租户；访问员支持密码和短信两种登录。开发者编号 jin 为 01。

## 同步核对
- [x] 已核对 `docs/ARCHITECTURE.md`：`redis`、`encrypt` 两行与第 5 节已更新；启动入口行挂上本文件名
