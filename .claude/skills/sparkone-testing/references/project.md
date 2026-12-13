# 项目约定

真实代码优先于历史报告。开发规范见 `CODE_RULES.md`，本地环境细节见 `docs/plans/next-reorg-local-env.md` 和根目录 `README.md`。

## 系统组成

| 部分 | 位置 | 技术栈 | 本地入口 |
|---|---|---|---|
| 后端 | `sparkone-admin`、`sparkone-modules/*`、`sparkone-common/*` | Java 21、Spring Boot、Maven（`./mvnw`） | `8084` |
| 管理端 | `web/` | Vue 3、Element Plus、**pnpm**、Vitest | `3000`，接口前缀 `/dev-api` |
| 移动端 | `user-ui/` | Vue 3、Vant、**npm**、Hash 路由 | 以启动日志为准 |
| 数据库 | PostgreSQL + Flyway | 迁移脚本在 `sparkone-admin/src/main/resources/db/migration/` | 开发库 `mystery-local`（PostgreSQL，连接信息通过环境变量注入，见 `env-example.properties`；测试专用库名以 `script/local` 与 `script/ci` 脚本的限制为准） |
| 缓存 | Redis | 地址、端口、库序号以 `application-dev.yml` 和环境变量为准，必须设口令 | |

后端模块：`sparkone-system`（系统和租户）、`sparkone-common/*`（公共能力）、`sparkone-admin`（启动入口）。神秘访客业务模块尚未建立，建成后在这里补充。

## 本地命令

```bash
# 环境：重建专用库（会清空 schema），启动后端
script/local/init-db.sh <env文件>
./mvnw -B -DskipTests package -P dev
script/local/start-admin.sh <env文件>

# 基础探测
script/local/smoke.sh [base_url] [clientId] [第二租户id]
script/local/probe-lists.sh

# 后端单测：根 pom 默认跳过测试，按 profile 的 @Tag 过滤
./mvnw -B -DskipTests=false -P dev -pl <模块> -am -Dtest=<类名> -Dsurefire.failIfNoSpecifiedTests=false test

# 前端
(cd web && pnpm install --frozen-lockfile && pnpm test && pnpm build:prod)
(cd user-ui && npm ci && npm run build)
node --test user-ui/tests/*.test.cjs
```

检查单测时要看实际执行数和跳过数，不能只看 `BUILD SUCCESS`。env 文件放仓库外。`init-db.sh` 会清空 schema，只能对专用测试库使用，不要指向开发库 `mystery-local` 或任何共享库。

## 容易误判的地方

- **HTTP 200 不等于成功。** 业务错误和不存在的端点都可能返回 HTTP 200，要看响应体 `code`。比如不存在的端点是 HTTP 200 + `code=404`，部分业务错误是 `code=500`。
- **请求头：** 登录后的请求要带 `Authorization: Bearer` 和 `clientid`。域名租户用 `X-Tenant-Code`，超管切换用 `X-Tenant-Dynamic`。
- **`/auth/tenant/list` 限流：** 每 IP 每分钟 20 次，脚本要留间隔。
- **本地和线上的差异：** dev 下验证码和加密通常关闭，线上的租户头由 Nginx 注入。移动端在 localhost 要设 `tenantCodeOverride`。管理端在 localhost 不带租户头，超管侧边栏的租户列表提示无权限属于本地配置。
- **Vite** 首次加载依赖时会整页重载，不是应用问题。
- **定时任务：** 租户通讯录同步等定时任务默认关闭或按 cron 周期执行，等待要留够时间，不要短等后判失败。
- **异步线程：** 后台线程可能丢失租户上下文。Redis 键带租户前缀，用无前缀的键查不到数据不代表没有。

## 测试数据

`S0-GATE` 只需要种子账号（基线 `admin`，租户 `000000`）。T1 需要提前准备：

| 别名 | 说明 |
|---|---|
| `root-admin` | 超级管理员 |
| `A-admin`、`B-admin` | 租户 A、B 的管理员 |
| `A-u1`、`A-u2` | 租户 A 的普通用户，部门不同 |
| `A-limited` | 只有极少权限的账号 |
| 数据范围角色 | 全部、自定义、本部门、本部门及以下、仅本人，各一个用户 |

账号密码保存在 run 目录**之外**、仓库之外的本地文件里，通过环境变量 `SPARKONE_QA_ACCOUNTS` 指向。`context.json` 只记别名和实体 ID。

本轮创建的数据要登记到 `context.json` 的 `fixtures` 和 `retained_data`。默认保留以便复现，清理需要用户授权。

## 问题的去向

- 用例结果：回归清单的结果列（新一轮加后缀，不覆盖历史）。
- 缺陷和决策：`docs/plans/2026-10-30-next-reorg-execution-plan.md` 的问题与风险登记（`R-*`）。
- 执行证据：`target/qa/runs/<runId>/`，不入库。
