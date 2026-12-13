# mystery 开发规范（框架 + 神访）

> AI 协作规则见 `AGENTS.md`，具体模块的写法见 `.claude/skills/mystery-coding/`。本文是给人和 AI 共用的通用规范。

本仓库分两部分：**框架**（`sparkone-common`、`sparkone-modules/sparkone-system`、`sparkone-admin`、`web`、`user-ui` 中的登录、系统管理、租户、监控等公共能力）和**神访业务**（神秘访客管理系统的业务模块，待建）。模块名、目录名和 Java 包名（`org.dromara`）沿用原有命名，不改。

## 1. 模块管理

```
新增模块 → 必须添加到父 pom.xml 的 <modules> 中
移除模块 → 先从 pom.xml 移除，再删除目录
```

## 2. 配置管理

```
配置文件统一放：src/main/resources/
环境配置：application-{env}.yml (env: dev/prod/local)
敏感配置：密码/密钥 禁止提交到 Git → 使用环境变量
```

**推荐的环境变量命名：**
```yaml
# 示例
password: ${DB_PASSWORD:默认值}
redis:
  password: ${REDIS_PASSWORD:}
```

## 3. 数据库变更

表结构变更和菜单、字典等平台数据变更，都写成 Flyway 迁移脚本，放 `sparkone-admin/src/main/resources/db/migration/`，应用启动时自动执行。不要手工执行 SQL，也不要直接操作生产数据库。

- 命名：`V{yyyyMMdd}_{n}__{模块}_{说明}.sql`，例如 `V20261215_1__system_xxx说明.sql`（日期、序号、说明按实际填写）
- 只用 PostgreSQL 语法，不写 `BEGIN/COMMIT`（Flyway 会把每个脚本放在一个事务里）
- DDL 和对应的数据回填放在同一个脚本里
- 菜单、字典数据使用固定 ID，并加 `ON CONFLICT DO NOTHING`
- 新业务表必须带 `tenant_id`，或者同步加入 `tenant.excludes`
- 大表建索引用 `CONCURRENTLY`，单独成一个脚本，并配同名 `.conf`（内容 `executeInTransaction=false`）
- 只针对特定环境的数据脚本放 `script/sql/ops/`，不进 Flyway
- 已执行过的脚本禁止修改（`script/ci/ci.sh migration-guard` 会检查），要改就新增脚本
- 表命名：模块名_功能名；框架的系统表用 `sys_` 前缀，神访业务表用各自模块的前缀，不使用 `sys_`

原仓库的历史脚本已并入基线，本仓库不保留。

## 4. 代码分层

```
controller  → 接收请求，只做参数校验和响应封装
service    → 业务逻辑，事务管理
mapper     → 数据库操作，禁止写业务逻辑
domain     → 实体类，只包含字段和 getter/setter
```

## 5. API 设计

```
RESTful 风格
GET    → 查询
POST   → 新增
PUT    → 更新
DELETE → 删除
```

## 6. Git 提交规范

```
feat:     新功能
fix:      修复 bug
refactor: 重构
config:   配置变更
docs:     文档
```

**示例：**
```
feat: 添加用户管理模块
fix: 修复登录超时问题
config: 更新 Redis 连接配置
fix(framework): 修复租户停用后旧会话未失效
```

**框架改动与神访业务改动分开提交：**

- 一次提交只包含一类改动，不把框架改动夹在业务提交里，也不反过来。
- 框架改动（公共模块、系统模块、登录与租户、`web` / `user-ui` 的公共外壳、构建与 CI、框架文档）的提交 scope 用 `framework`，如 `feat(framework): ...`、`fix(framework): ...`。
- 神访业务改动使用对应业务模块名作 scope，不使用 `framework`。
- 同一个需求既要改框架又要改业务时，拆成两个提交：先提交框架改动，再提交依赖它的业务改动。

## 7. 开关控制

```
新功能 → 默认关闭 → 通过配置开启
配置路径：application.yml → 自定义配置段
```
