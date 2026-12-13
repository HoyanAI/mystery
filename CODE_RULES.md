# mystery 开发规范（框架 + 神访）

> AI 协作规则见 `AGENTS.md`，具体模块的写法见 `.claude/skills/mystery-coding/`。本文是给人和 AI 共用的通用规范。

本仓库分两部分：**框架**（`sparkone-common`、`sparkone-modules/sparkone-system`、`sparkone-admin`、`web`、`user-ui` 中的登录、系统管理、租户、监控等公共能力）和**神访业务**（神秘访客管理系统的业务模块，只建一个模块 `sparkone-gs`，待建）。模块名、目录名和 Java 包名（`org.dromara`）沿用原有命名，不改。

## 1. 模块管理

新增或移除后端模块，按技能 `.claude/skills/mystery-coding/references/new-module.md` 办。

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

- 命名：`V{yyyyMMdd}.{开发者编号2位}{序号2位}__{模块}_{说明}.sql`，例如 `V20261220.0101__gs_store_init.sql`。开发者编号由负责人分配（jin 是 01），序号是该开发者当天的第几个脚本，从 01 起。
- Flyway 版本号只能由数字和点、下划线组成，不能含字母，所以不用 `j1` 这类代号。版本号按点分段、逐段当数字比较：`1`、`2` 小于 `20261220.0101`，`20261220.0102` 小于 `20261220.0201`，`20261220.0201` 小于 `20261221.0101`（已用仓库依赖的 Flyway 核对）。
- 同一天内按“开发者编号加序号”排序，不按先后。合入 `next` 前，新脚本的版本号必须大于 `next` 上已有的最大版本号；生产环境 `out-of-order` 为 false，乱序会导致上线失败。版本号不够大就改名（尚未合入的脚本可以改）。`script/ci/ci.sh migration-guard` 会检查命名、重复和这一条。
- 只用 PostgreSQL 语法，不写 `BEGIN/COMMIT`（Flyway 会把每个脚本放在一个事务里）
- DDL 和对应的数据回填放在同一个脚本里
- 菜单、字典数据使用固定 ID，并加 `ON CONFLICT DO NOTHING`
- 新业务表必须带 `tenant_id`，或者同步加入 `tenant.excludes`
- 大表建索引用 `CONCURRENTLY`，单独成一个脚本，并配同名 `.conf`（内容 `executeInTransaction=false`）
- 只针对特定环境的数据脚本放 `script/sql/ops/`，不进 Flyway
- 已执行过的脚本禁止修改（`script/ci/ci.sh migration-guard` 会检查），要改就新增脚本
- 表命名：前缀_功能名；框架的系统表用 `sys_` 前缀，神访业务表一律用 `gs_` 前缀，不使用 `sys_`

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

格式：`类型(scope): 说明`。**scope 必填。**

| 类型 | 含义 |
|---|---|
| `feat` | 新功能 |
| `fix` | 修复 bug |
| `refactor` | 重构 |
| `perf` | 性能优化 |
| `test` | 测试 |
| `config` | 配置变更 |
| `chore` | 构建、依赖、杂项 |
| `docs` | 文档 |

| scope | 用于 |
|---|---|
| `framework` | 框架改动 |
| `gs` | 神访业务，不分子域或跨子域 |
| `gs-<子域>` | 神访业务的某个子域，如 `gs-store`、`gs-visitor` |

神访需求与方案文档写 `docs(gs)`，框架文档写 `docs(framework)`。

**示例：**
```
feat(gs-store): 添加门店库列表与导入
fix(framework): 修复租户停用后旧会话未失效
config(framework): 更新 Redis 连接配置
docs(gs): 补充账号与租户方案
chore(framework): 升级依赖修复高危漏洞
```

**框架改动与神访业务改动分开提交：**

- 一次提交只包含一类改动，不把框架改动夹在业务提交里，也不反过来。
- 框架改动（公共模块、系统模块、登录与租户、`web` / `user-ui` 的公共外壳、构建与 CI、框架文档）的 scope 用 `framework`。
- 神访业务改动用 `gs` 或 `gs-<子域>`，不使用 `framework`。
- 同一个需求既要改框架又要改业务时，拆成两个提交：先提交框架改动，再提交依赖它的业务改动。

## 7. 开关控制

```
可选集成和外部依赖 → 默认关闭 → 通过配置开启
配置路径：application.yml → 自定义配置段
```

适用于邮件、短信、AI、企业微信等可选集成和外部依赖。神访业务主流程（任务、答卷、评分、报告等）不适用，不做开关。
