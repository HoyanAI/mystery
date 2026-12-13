# next-reorg 本地基线环境（T0.3）

> 2026-10-30 更新（T3.6）：本地库改由 Flyway 初始化。`script/local/init-db.sh <env文件>` 只清空 schema，之后启动应用就会从 V1 开始建表。下面的脚本顺序和漂移记录是生成基线时的历史，脚本已移到 `script/sql/archive/`。

日期：2026-10-30（原仓库）。基线：`next-reorg`@`9ab2c6c`（Spring Boot 3.4.6 / JDK 21）。
结论：按本文的脚本顺序与补丁，可在空库上得到可启动的库，`sparkone-admin` 以 dev profile 启动成功，冒烟全部通过。

## 1. 环境

- PostgreSQL 17.11（局域网），专用空库（库名由 `DB_URL` 决定；mystery 的开发库为 `mystery-local`）。连接信息放在仓库外的 env 文件里（导出 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`），**不进仓库**。
- 本机没有 `psql` 和 Docker，SQL 通过 JDBC 执行（`script/local/SqlRunner.java`，pgjdbc 42.7.5 jar 取自 `~/.m2`）。
- Redis：私有实例，端口 6380。dev 配置总会发送 AUTH，所以实例要设口令。
- JDK 21，`./mvnw`（Maven 3.9.9）。

```bash
# 1) Redis
redis-server --port 6380 --bind 127.0.0.1 --save '' --appendonly no --daemonize yes --dir <scratch>
redis-cli -p 6380 config set requirepass localredis
# 2) 重建库（会 DROP SCHEMA public CASCADE，只能对专用空库用；脚本内置的库名安全闸以脚本实际内容为准）
script/local/init-db.sh <env文件>
# 3) 打包并启动
./mvnw -B -DskipTests package -P dev
script/local/start-admin.sh <env文件>        # 监听 8084
# 4) 冒烟
script/local/smoke.sh [base_url] [clientId] [第二租户id]
script/local/probe-lists.sh                   # 各管理端 /list 探测缺表缺列
# 5) 收尾
redis-cli -p 6380 -a localredis shutdown nosave
```

## 2. 历史：旧脚本重放与漂移记录（已删除）

原仓库在接入 Flyway 之前，用 33 个零散 SQL 脚本加本地补丁重建空库，并记录了脚本与实体之间的漂移（菜单 `tenant_id` 列、菜单 ID 冲突、脚本顺序、`sys_config.config_id` 默认值等）。这些脚本大部分属于已删除的业务模块，漂移记录已被 Flyway 基线取代，所以本节不再保留。mystery 的数据库只由 `sparkone-admin` 下的 Flyway 迁移脚本建立，规则见 `script/ci/README.md` 与根目录 `README.md`。

## 4. 启动覆盖（全部通过命令行属性，不改提交的配置）

`script/local/start-admin.sh` 使用的覆盖：

| 属性 | 值 | 原因 |
|---|---|---|
| `spring.profiles.active` | `dev` | |
| `spring.datasource.dynamic.datasource.master.url/username/password` | 取自 env 文件 | dev 配置指向公网库 |
| `spring.data.redis.host/port/password` | `127.0.0.1` / `6380` / 私有口令 | |
| `captcha.enable` | `false` | 冒烟无需验证码 |
| `mail.enabled` | `false` | dev 配置有邮件服务，避免启动或使用时连接外网 |

说明：`api-decrypt.enabled` 在 `application-dev.yml` 里本来就是 `false`，不需要覆盖。dev 下 snail-job、warm-flow、sse、websocket、Spring Boot Admin 本身都是关闭的。
其他远程服务（OSS、短信、邮件、第三方登录）只在业务调用时才连接，启动期不连，保持默认。应用启动日志无 ERROR，只有一条 MyBatis-Plus `DefaultSqlInjector` 的 WARN。

## 5. 冒烟结果（`script/local/smoke.sh`）

| 检查 | 结果 |
|---|---|
| `GET /auth/tenant/list`（头 `X-Tenant-Code: root`） | 200，返回租户列表；不带该头返回 403（代码设计如此） |
| `sys_client` 取 clientId | `e5cd7e4891bf95d1d19206ce24a7b32e`（PC 端，password,social） |
| `POST /auth/login`（admin / 基线默认密码，租户 000000） | 200，拿到 access_token |
| `GET /system/user/getInfo` | 200，用户 admin，角色 superadmin |
| `GET /system/menu/getRouters` | 200，顶级路由（以实际菜单数据为准） |
| 租户切换 | 通过 API 新建套餐和租户（`smoke2`，tenantId 为自动生成），带 `X-Tenant-Dynamic: <tenantId>` 请求 `/system/user/list`：默认租户返回 admin、test、test1 共 3 个用户，切换后只返回新租户的 `smokeadmin`，隔离正确。（切换用的是请求头 `X-Tenant-Dynamic`，仓库里没有 `/dynamic` 接口） |
| `probe-lists.sh`（28 个 `/list`） | 所有可直接访问的列表均 200；其余 500/404 是缺少必填参数或接口路径不存在，不是缺表 |

最终在"重建库 → 启动 → 冒烟"的干净循环中再验证一次，通过（第二租户检查只在第一轮做过，重建后租户被清空）。

## 6. 给后续任务的提示

- T2.x 每次改完依赖：`./mvnw -B -DskipTests package -P dev`，再 `start-admin.sh` + `smoke.sh`。
- Flyway 基线已建立，新增表结构一律走 Flyway 迁移脚本。
- `script/local/.work/` 是 `init-db.sh` 生成的补丁副本目录，已 gitignore。

## 补充（2026-10-30，T1.3 合入后）

- env 文件里必须再导出 `SA_TOKEN_JWT_SECRET`：长度 ≥ 32，不能是公开的默认值，可以用 `openssl rand -base64 48` 生成。没有它应用会拒绝启动，并提示「JWT 签名密钥未配置」。
- dev 配置里已经没有数据库账号和密码的默认值（T1.4），`start-admin.sh` 通过命令行覆盖传入，不受影响。
- 本地 actuator：没有配置 `MONITOR_USERNAME` / `MONITOR_PASSWORD`（或命令行 `--spring.boot.admin.client.username/password`）时，`/actuator/**` 一律返回 401（T1.6）。
- 框架的全局异常处理会对「不存在的端点」返回 HTTP 200，响应体里 `code=404`。判断端点有没有暴露，要看响应体，或者看 `/actuator` 首页的 `_links`。
- （T1.8 合入后）env 文件里还必须导出 `SOCIAL_STATE_SECRET`（≥ 32 字符，用 `openssl rand -base64 48` 生成），否则应用会拒绝启动。prod profile 下还需要 `REDIS_PASSWORD`（已经没有默认值了）。
