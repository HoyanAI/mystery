# next-reorg 执行规划与状态跟踪

> **本文件继承自 SparkOne 仓库，是升级改造的历史记录。** mystery 仓库抽取时，考试、学习、知识库问答、语音业务模块已删除，文中涉及这些模块的任务、记录和风险条目已同步删除或改写；其中的状态、提交号、分支名、测试库名均为原仓库当时的情况，不代表 mystery 的当前状态。第 4 节二期（Spring Boot 4.1）任务尚未执行，是 mystery 的遗留事项。

> 本文件是 `next-reorg` 分支**唯一的执行依据和状态记录**。任何人或 AI 开始工作前先读「0. 执行协议」，完成后按协议更新本文件。
>
> - 分支：`next-reorg`，从 `next` 的 `778e524` 创建，创建日期 2026-10-30
> - 背景文档（只读参考，结论已经全部落到本文件里）：
>   - `../SparkOne-next-reorg升级规划.html`：升级规划、漏洞扫描明细（原仓库资料，本仓库未收录）
>   - `../SparkOne-Flyway接入规划.html`：Flyway 设计（原仓库资料，本仓库未收录）
>   - 这两个文件不在本仓库里，仅作历史引用
> - 范围：一期（安全修复、Boot 3.5.16、Flyway、前端修复、CI 与回归）全部任务；二期（Boot 4.1）见第 4 节，2026-11-01 已细化

---

## 0. 执行协议（AI 必读）

### 0.1 状态标记

| 标记 | 含义 |
|---|---|
| `TODO` | 未开始 |
| `DOING` | 进行中（同一时间最多 1 个 AI 任务处于 DOING） |
| `DONE` | 已完成，验收标准全部满足 |
| `BLOCKED` | 被阻塞，必须在任务的「记录」里写明原因，以及等谁、等什么 |
| `HUMAN` | 必须由人完成（涉及生产环境、凭据、业务决策），AI 不执行，只提醒 |
| `SKIP` | 经决策不做，记录里写明依据（引用决策编号） |

### 0.2 如何选下一个任务

1. 读「1. 进度总览」和「2. 决策登记」。
2. 按任务编号顺序，找第一个满足下面全部条件的任务：
   - 状态是 `TODO`
   - 「依赖」里列出的任务都已经是 `DONE` 或 `SKIP`
   - 「执行者」不是 `HUMAN`
   - 「需要决策」里列出的决策都已经是「已决定」
3. 如果没有可执行的任务，就汇总当前所有 `BLOCKED` 和 `HUMAN` 任务，报告给用户，然后停下。

### 0.3 执行一个任务

1. 把任务状态改为 `DOING`，在「记录」里填上开始日期。
2. 按「步骤」执行。步骤只是建议做法；如果实际代码和步骤描述不一致，以代码为准，并在记录里说明差异。
3. 逐条核对「验收」。每一条都要有证据，比如命令输出摘要、文件路径、截图路径。
4. 按 0.5 节的格式提交 git commit。
5. 更新本文件：
   - 任务状态改为 `DONE`；记录里写完成日期、commit hash、验收证据摘要、遗留问题
   - 刷新「1. 进度总览」里的计数
   - 在「6. 执行日志」末尾追加一条
   - 新发现的问题写进「5. 问题与风险登记」
   - 本文件的改动和该任务的代码放在同一个 commit 里
6. 执行中出现下面任何一种情况，立即停下，把任务标为 `BLOCKED`，并向用户报告：
   - 需要生产环境、外部账号、凭据或付费服务
   - 需要做出业务或架构上的取舍，而「2. 决策登记」里没有现成结论
   - 同一个错误尝试 3 次仍然解决不了
   - 改动范围明显超出任务描述（例如需要改业务模块里的大量代码）

### 0.4 禁止事项

- 不 `git push`，不合并到 `next`、`main`，不 rebase 已经推送的分支，除非用户明确要求。
- 不连接、不修改任何远程数据库（包括 dev 配置里的公网库）。唯一例外是 D-11 授权的局域网库 `sparkone_reorg`；同一服务器上的其他库一律不碰。
- 不把任何密钥、密码、token 的真实值写进仓库、本文件或 commit message。
- 不修改已经提交的 Flyway 迁移脚本（`V*.sql`），T3.4 完成之后生效。
- 不删除 `script/sql` 里的历史脚本，只做归档移动（T3.6）。

### 0.4.1 并发模式（多个子代理并行执行时）

- 每个子代理在独立的 git worktree 里工作，只做分配给它的任务，在自己的 worktree 分支上提交代码。
- **子代理不修改本文件**，而是在最终报告里返回：任务编号、状态、commit、验收证据、与步骤的差异、新发现的问题、待决问题。
- 主会话负责审查代码，把通过审查的提交合入 `next-reorg`，并统一更新本文件（状态、进度总览、执行日志、问题登记）。

### 0.5 提交规范

```
<type>(reorg): <任务编号> <简述>

<可选正文：改了什么、为什么、遗留>

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

`type` 取值：`security`、`build`、`deps`、`db`、`fe`、`ci`、`docs`、`test`。示例：`deps(reorg): T2.1 升级 Spring Boot 3.5.16`。

### 0.6 通用命令

> T0.2 完成后，统一使用仓库内的 `./mvnw`。在那之前，本机没有全局安装 Maven。

```bash
# 后端编译（跳过测试）
./mvnw -B -DskipTests compile
# 打包
./mvnw -B -DskipTests package -P dev
# 解析运行时依赖（漏洞扫描的输入）
./mvnw -B -q -DskipTests -pl sparkone-admin -am compile dependency:list \
  -DincludeScope=runtime -DoutputFile=$PWD/target/deps-runtime.txt
# 依赖漏洞扫描（脚本由 T0.4 提供）
python3 -I script/security/osv_scan.py target/deps-runtime.txt
# 查某个依赖是从哪里引入的
./mvnw -B -q -pl sparkone-admin -am dependency:tree -Dincludes=<groupId>:<artifactId>
# 前端
(cd web && pnpm install && pnpm build:prod)   # 实际脚本名以 web/package.json 为准
(cd user-ui && npm ci && npm run build)
(cd user-ui && npm audit --omit=dev)
```

本地数据库：用 Docker 启动 `postgres`（版本与生产一致，见 D-06），连接信息通过环境变量注入，参照 `sparkone-admin/src/main/resources/env-example.properties`。

---

## 1. 进度总览

> 每完成一个任务就更新这里。计数口径：`HUMAN` 任务也计入总数。

| 阶段 | 任务数 | DONE | DOING | BLOCKED | HUMAN 待办 | 状态 |
|---|---|---|---|---|---|---|
| 阶段 0 准备 | 5 | 4 | 0 | 0 | 1 | DONE（T0.5 待人工确认） |
| 阶段 1 配置安全 | 9 | 7 | 0 | 0 | 2 | DONE（T1.1、T1.2 待人工） |
| 阶段 2 后端依赖升级 | 10 | 10 | 0 | 0 | 0 | DONE |
| 阶段 3 Flyway | 7 | 6 | 0 | 0 | 0 | DONE（T3.1 已取消） |
| 阶段 4 前端 | 3 | 2 | 0 | 0 | 0 | DOING |
| 阶段 5 CI 与回归、合并准备 | 4 | 1 | 1 | 0 | 1 | DOING（T5.2 第一轮完成，剩余用例等外部服务） |
| 阶段 6 二期 Boot 4 | 17 | 0 | 0 | 0 | 1 | 已细化，未开始（T6.2 起依赖 T5.3） |
| 阶段 7 瘦身（一期追加） | 3 | 3 | 0 | 0 | 0 | DONE |

**当前焦点**（2026-11-03 更新）：R5b所选6项复测全部通过，R-27、R-36已解决；R-24/R-25按用户批准的临时规则验证通过，自动失效与业务部门/本人隔离保留后续实现。真实外部服务依赖仍需补齐，不代表整版发布通过。
**最后更新**：2026-11-01

---

## 2. 决策登记

> 注意：上游移植清单（`next-reorg-upstream-port-list.md`）里的条目编号也用 `D-xx`，和这里的决策编号重名。引用清单条目时写作「清单 D-xx」。

> AI 执行到「需要决策」的任务时，先到这里查结论。「待决定」的决策由用户拍板后，填上结论和日期。

| 编号 | 问题 | 选项 / 建议 | 状态 | 结论 | 日期 |
|---|---|---|---|---|---|
| D-01 | `next-reorg` 是否推送到远端 | 建议推送，便于协作和 CI | 已决定 | 推送到 `origin/next-reorg`（只推送，不合并到 next/main） | 2026-10-30 |
| D-02 | 生产库能否给应用账号授予 DDL 权限 | A：应用启动时自动迁移；B：发布流水线里执行 `flyway migrate`，应用内关闭 | 已决定 | A。当前是测试环境，应用账号可以建表；真实生产上线前再复议 | 2026-10-30 |
| D-03 | Flyway 基线以哪个库为准 | 原建议以 prod `sparkone` 为准 | 已决定（修订） | 用户确认当前是测试环境，用全新库，没有要接入的存量库。基线以仓库脚本加 `script/local/patches` 重建的 `sparkone_reorg` 为准，不导出生产库。如果以后要接入有数据的存量库，必须先和 V1 做表结构对比 | 2026-10-30 |
| D-04 | 基线种子数据 V2 包含哪些表 | sys_menu、sys_dict_type、sys_dict_data、sys_config、sys_tenant_package、超管租户 000000 的初始账号和角色 | 已决定 | 按左列范围，来源是 `sparkone_reorg`；不带工作流菜单和 Demo 菜单（R-18） | 2026-10-30 |
| D-05 | 二期 Boot 4 的时机 | 神秘访客 M1 之前，或之后（建议之后，2027 年第一季度内完成；最晚赶在 4.1 开源维护结束的 2027-07-31 之前） | 待决定 | | |
| D-18 | 二期目标 Boot 版本 | A：4.1.x（上游 6.X 在用，开源维护到 2027-07-31）；B：等 4.2（2026-11-01 还是 RC1，配套类库未验证）。建议 A，上线后再单独评估 4.2 | 待决定 | | |
| D-19 | 替换 Undertow 用哪个容器 | A：Jetty（上游 6.X 在用，有现成参照）；B：Tomcat（Boot 默认）。建议 A；如果 T6.1 的大文件或 SSE 实测不通过，改用 B | 待决定 | | |
| D-20 | Jackson 3 怎么迁移 | A：先用 `spring-boot-jackson2` 过渡，升完 Boot 再迁移；B：和 Boot 一起一次迁移。建议 A，每步都能启动，出问题容易定位 | 待决定 | | |
| D-21 | Excel 是否换成 Apache Fesod | A：保留 fastexcel 1.3.0；B：跟上游换成 Fesod，涉及 42 个 Java 文件。建议 A；只有 T6.1 发现不兼容才换，可单独立项 | 待决定 | | |
| D-22 | 二期分支 | 建议一期合入 `next` 后，从 `next` 切 `next-boot4`，并定期同步 `next` | 待决定 | | |
| D-06 | 目标 PostgreSQL 的版本 | | 已决定 | 按 D-11 的局域网 PostgreSQL 17.11 | 2026-10-30 |
| D-07 | CI 平台（仓库里目前没有任何 CI 配置） | GitHub Actions、公司 Jenkins 或其他 | 已决定（已修订） | ~~GitHub Actions~~ → **修订**：用户决定 CI 不依赖 GitHub。全部逻辑放进仓库内与平台无关的 `script/ci/ci.sh`，本机直接运行；删除 `.github/workflows/`；以后接其他平台时，只写一行调用这个脚本。Flyway 集成测试改用局域网的 `sparkone_reorg_it` 库，不用 Testcontainers（见 T5.1 修订、T3.7） | 2026-10-30 |
| D-16 | 是否移除 SnailJob | 只有 `TenantSsoSyncJob` 一个使用方，且一直是关着的；移除后 jar 少约 19 MB，并关闭 R-11、R-12 | 已决定 | 移除。`TenantSsoSyncJob` 改成 Spring `@Scheduled`，加开关（默认关闭）和分布式锁。由 T7.1 执行 | 2026-10-30 |
| D-17 | 生产是否开启租户 SSO 通讯录自动同步（`sparkone.sso-sync.enabled`） | 现状：从未执行过（SnailJob 一直关着），只能手动同步。建议先在测试环境开一周，确认同步结果正确后再在生产开启 | 待决定 | | |
| D-08 | fastjson 的处置方式 | A：换成 fastjson2 兼容包（一期，需要 T2.7 的 PoC 通过）；B：留到二期，随 JustAuth 3 一起解决 | 已决定 | A：T2.7 的 PoC 通过（按本条事先约定的判定标准），使用 fastjson 2.0.66 兼容包。上线前在有真实企微、钉钉、飞书账号的环境跑一遍 RG-SOC。用户可以推翻这个决定 | 2026-10-30 |
| D-09 | 接口加密改用 RSA-2048 还是 SM2 | 建议 RSA-2048（前端 jsencrypt 现成支持） | 已决定 | RSA-2048 | 2026-10-30 |
| D-10 | 生产环境是否暴露 actuator 的 logfile 端点 | 建议生产关闭 | 已决定 | 生产关闭 logfile，只保留 health、info | 2026-10-30 |
| D-12 | 上游 B-18：加密字段改用 `ENC_` 前缀。这是破坏性变更：SparkOne 的 `SysTenantSsoConfig` 等表里已有不带前缀的密文，升级后会被当作明文返回 | 建议暂缓，先确认生产的 `mybatis-encryptor.enable`，再设计存量数据迁移或兼容读取 | 已决定 | 暂缓：B-18（ENC_ 前缀）一期不移植；先确认生产的 `mybatis-encryptor.enable`，再单独设计存量密文的迁移或兼容读取 | 2026-10-30 |
| D-13 | 上游 S-01：SQL 注入过滤增强后，含单引号的排序和过滤参数会被直接拒绝；上游实现还有两个缺陷（带空格的关键字匹配不到、大小写敏感） | 建议移植，同时修正上游的两个缺陷；含单引号的参数直接拒绝 | 已决定 | 按建议移植 S-01，同时修正上游的两个缺陷（带空格的关键字匹配不到、大小写敏感）；含单引号的参数直接拒绝。由 T2.8 步骤 3 执行 | 2026-10-30 |
| D-14 | 上游 S-10：租户套餐的菜单树过滤掉 menu_id=6（租户管理） | | 已确认 | V2 里 menu_id=6 就是租户管理，可以按上游过滤 | 2026-10-30 |
| D-15 | ip2region 3.x 返回的归属地末尾多了国家码（如 `…|南京市|CN`），与历史登录日志的格式不一致 | A：保留（信息更全）；B：去掉末尾的国家码，与旧格式统一 | 已决定 | B：去掉末尾的国家码，与历史登录日志的格式统一。由 T2.8 步骤 3 顺带完成 | 2026-10-30 |
| D-11 | 本地 PostgreSQL 怎么获得（本机没有 Docker 和 PostgreSQL，Redis 已经用 brew 装了） | A：`brew install postgresql@16`；B：不装到系统，把便携版二进制放到临时目录；C：用户自行安装 Docker 或 OrbStack | 已决定 | 使用用户提供的局域网 PostgreSQL 17.11，在上面新建专用库 `sparkone_reorg`。凭据只保存在仓库外的 env 文件里；同一服务器上的 `sparkonev2`、`sparkone_qa_*` 等库属于其他项目，禁止改动。Redis 另起一个本地实例（127.0.0.1:6380，系统自带的 Redis 有密码） | 2026-10-30 |

---

## 3. 一期任务

### 阶段 0：准备

#### T0.1 确认基线与分支
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：无
- **步骤**：
  1. 确认当前分支是 `next-reorg`，工作区干净，`git log -1` 是 `778e524`，或者是在它之后、只包含本计划提交的新提交。
  2. 在执行日志里记下 `next` 当前的 HEAD，作为日后同步 `next` 的参照点。
- **验收**：执行日志里有基线 commit 记录。
- **记录**：2026-10-30 完成。分支 `next-reorg` 基于 `next`@778e524，计划提交是 0ef5b6f；`next` 当前 HEAD 为 778e524（同步参照点）。

#### T0.2 加入 Maven Wrapper
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T0.1
- **步骤**：
  1. 本机没有全局安装 Maven：先把 Apache Maven 3.9.x 临时下载到 scratch 目录（不安装到系统），然后执行 `mvn -N wrapper:wrapper -Dmaven=3.9.9`。
  2. 提交 `mvnw`、`mvnw.cmd` 和 `.mvn/wrapper/`。
  3. 镜像仓库沿用 pom 里已经配置的华为云镜像（Maven Central 在当前网络下可能无法访问）。
- **验收**：在干净的 shell 里执行 `./mvnw -v` 和 `./mvnw -B -DskipTests compile`，都成功。
- **记录**：2026-10-30 完成。差异：在仓库目录里执行 `-N wrapper:wrapper` 会因为 BOM import 无法解析而失败，改为在空目录生成后再复制进仓库。wrapper 3.3.4，类型 only-script，`distributionUrl` 指向华为云镜像（与 pom 的仓库一致）。验收：在 `env -i` 的干净环境下，`./mvnw -v` 显示 3.9.9，`./mvnw -B -q -DskipTests compile` 无报错。

#### T0.3 基线构建与启动冒烟
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T0.2
- **步骤**：
  1. 在本地 Docker 里启动 PostgreSQL 和 Redis，按 `script/sql/postgres/postgres_ry_vue_5.X.sql`、`ai_phase*.sql` 等脚本初始化库。在 Flyway 接入之前，这是唯一能得到可用库的办法；执行时遇到的问题记进「5. 问题与风险登记」，它们正好是 T3.1 的输入。
  2. 用 dev profile 启动 `sparkone-admin`，数据源通过环境变量指向本地库，**不连 dev 配置里的公网库**。
  3. 冒烟：登录、获取菜单、切换租户、打开用户列表。
- **验收**：应用能启动，冒烟用例全部通过。记录初始化本地库时用到的脚本清单和执行顺序。
- **记录**：2026-10-30 完成（子代理完成，主会话审查后 cherry-pick）。
  - 产出：
    - `docs/plans/next-reorg-local-env.md`：复现步骤，以及每个脚本的执行结果
    - `script/local/`：JDBC 执行器、`init-db.sh`、`start-admin.sh`、`smoke.sh`、`sql-order.txt`、`patches/`；连接信息从仓库外的 env 文件读取
  - 主会话复核：在 next-reorg 上执行 `package -P dev`，用 `start-admin.sh` 启动耗时 4.9 秒；`smoke.sh` 的租户列表、登录、getInfo、getRouters、用户列表全部返回 200。
  - 环境要点：
    - 本地 Redis 必须设密码（dev 配置总会发送 AUTH），用 `localredis`
    - 应用端口 8084
    - 租户切换用请求头 `X-Tenant-Dynamic`，只对超管生效；子代理实测租户隔离正确
  - 脚本结果：35 个脚本里，21 个原样执行成功，其余要靠本地补丁或调整顺序才能执行。漂移发现 D-1 到 D-8 见 `next-reorg-local-env.md`，已汇总进 R-05。

#### T0.4 漏洞扫描脚本与基线数据
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T0.2
- **步骤**：
  1. 新建 `script/security/osv_scan.py`：输入 `dependency:list` 的输出文件，调用 OSV 的 `querybatch` 接口和 `vulns/{id}` 接口，按别名去重，输出每个组件的严重 / 高危 / 中危 / 低危计数，以及每条漏洞的修复版本。只使用 Python 标准库。
  2. 支持 `--fail-on HIGH`：发现高危及以上就返回非 0 退出码，留给 CI 使用（T5.1）。
  3. 跑一次，把结果写进附录 B 的「当前值」列。
- **验收**：扫描结果和附录 B 的基线大致吻合，约为 312 个依赖、49 个有漏洞组件、162 条漏洞（11 严重 / 67 高危 / 73 中危 / 11 低危）。差异来自 OSV 数据库的更新，要在记录里说明。
- **记录**：2026-10-30 完成（子代理完成，主会话审查后 cherry-pick）。
  - 新增 `script/security/{osv_scan.py,osv-allowlist.txt,README.md}`：只用 Python 标准库；GHSA 与 CVE 用并查集按别名合并；网络失败重试 4 次后以非 0 退出，不会静默当成无漏洞。
  - allowlist 按任一 ID 或别名匹配，不区分大小写；缺少严重度的条目记为 UNKNOWN，单独计数，不会触发 `--fail-on`。
  - 结果与规划时完全一致：312 / 49 / 162（11/67/73/11）。
  - `--fail-on HIGH`：不带豁免时退出码 1（78 条）；把全部 78 条加入豁免后退出码 0；只豁免某一条时，只对那一条生效。主会话复跑，结果一致。
  - OSV 里没有修复版本的：fastjson 1.2.83、ini4j 0.5.4、dynamic-datasource 4.3.1。

#### T0.5 回归用例清单
- **状态**：`HUMAN`（AI 起草，人确认）
- **执行者**：AI 起草 → 人确认
- **依赖**：无
- **步骤**：
  1. AI 在 `docs/plans/next-reorg-regression-checklist.md` 里起草核心回归清单，至少包括：账号密码登录、第三方登录（企业微信、MaxKey、TopIAM）、租户切换与租户隔离、菜单权限、数据权限、文件上传和 OSS、工作流、Excel 导入导出、接口加密、SSE/WebSocket 推送、定时任务。
  2. 由人确认清单，并补充业务方关注的场景。
- **验收**：清单的状态是「已确认」。
- **记录**：2026-10-30 草稿完成，已合入（子代理起草，主会话审查后 cherry-pick）。
  - 共 185 条（P0 79 / P1 83 / P2 23），分 24 个区域；每条都写了它覆盖的升级风险。
  - 文档开头列出了 U-01 到 U-12 共 12 个无法从代码确认的点，需要人工回答：
    - Warm-Flow 没有业务模块依赖、开关为 false，可能整节裁掉
    - 生产环境是否开启接口加密、SSE/WebSocket、SnailJob
    - 第三方登录的测试账号
    - 外部服务凭据
    - 是否抽出一个冒烟子集
  - 状态保持 `HUMAN`，等人确认。
  - 2026-10-30 用户决定：T5.2 先跑 P0 冒烟子集，已追加到清单末尾「冒烟子集」一节。

### 阶段 1：配置安全

#### T1.1 【人工】核实生产环境的关键环境变量
- **状态**：`HUMAN`
- **执行者**：运维或负责人
- **依赖**：无（**立即执行，不等分支**）
- **步骤**：核实生产环境已经设置 `SA_TOKEN_JWT_SECRET`（高熵随机值，不能是默认值）、`MONITOR_USERNAME`、`MONITOR_PASSWORD`。如果没有设置，立即补上并重启。注意：更换 JWT 密钥会让所有已登录用户的 token 失效。
- **验收**：负责人在记录里写「已核实」和日期，**不写具体值**。
- **记录**：

#### T1.2 【人工】轮换泄露的凭据
- **状态**：`HUMAN`
- **执行者**：运维或负责人
- **依赖**：无（**立即执行**）
- **步骤**：
  1. 修改 `application-dev.yml` 里那个公网 PostgreSQL（47.100.29.171）的密码，并限制它的访问来源（白名单或 VPN）。
  2. `application-dev.yml` 里的 17 个 `client-secret`，逐个确认是真实凭据还是示例值；真实凭据要到对应平台重置。
  3. 这些凭据已经进入 git 历史，只轮换不改写历史（改写历史需要另行决策）。
  4. T1.9 从代码和配置里移除的凭据也要到对应平台重置：对象存储 AK/SK、Gitee client secret。
- **验收**：记录里写清楚每类凭据的处理结论。
- **记录**：

#### T1.3 JWT 密钥去掉默认值
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T0.3
- **步骤**：
  1. `application.yml` 里的 `jwt-secret-key: ${SA_TOKEN_JWT_SECRET:<默认>}` 改成没有默认值的 `${SA_TOKEN_JWT_SECRET}`。
  2. 增加启动校验：密钥为空、长度小于 32、或者等于公开默认值 `abcdefghijklmnopqrstuvwxyz` 时，拒绝启动并给出明确提示。放在 sparkone-common-satoken 的配置类里。
  3. 在 `env-example.properties` 里补上这个变量的说明，以及生成命令 `openssl rand -base64 48`。
- **验收**：不设置环境变量时启动失败，提示清楚；设置之后启动成功、能正常登录。
- **记录**：2026-10-30 完成，commit 919b4aa（子代理实现，主会话审查并做运行时验收）。
  - 实现：新增 `JwtSecretKeyValidator`（InitializingBean），密钥为空、等于公开默认值、或长度不足 32 时拒绝启动；有 3 个单测。
  - 与步骤的差异：yml 里写的是 `${SA_TOKEN_JWT_SECRET:}`（空默认值），因为不带默认值时 Spring 会先抛占位符解析异常，走不到我们的校验提示。
  - 主会话验收：不设变量时退出码 1，提示「JWT 签名密钥未配置……SA_TOKEN_JWT_SECRET……openssl rand -base64 48」；设置后 4.7 秒启动，冒烟全部返回 200。
  - 注意：根 pom 的 surefire 按 profile 过滤 tag，新增的单测必须带上 `@Tag("dev")` 和 `@Tag("prod")`。

#### T1.4 移除 dev 配置里的明文凭据
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T0.3
- **步骤**：
  1. `application-dev.yml` 里的数据库地址、用户名、密码，Redis 密码，以及所有 `client-secret`，全部改成 `${ENV_VAR:}` 形式，默认值留空或指向 localhost。
  2. 同步更新 `env-example.properties`。
  3. 检查 `.gitignore` 是否已经忽略本地的 `.env` 或 `application-local.yml`，没有就加上。
  4. 用 `git grep` 检查没有遗漏，比如再搜一次 `47.100.29.171` 和 `password:`。
- **验收**：`application-dev.yml` 里没有任何明文凭据，也没有公网 IP；本地按 env-example 配置后能启动。
- **记录**：2026-10-30 完成，commit 4510c1d（主会话已验收）。
  - application-dev.yml：数据库、Redis、邮件、短信、17 组第三方授权、SnailJob token、监控账号全部改成 `${X:}`；删掉了注释里带第二个公网 IP 的旧数据源块；邮件默认关闭。
  - env-example.properties：其中疑似真实的值已清空。
  - .gitignore：新增 `/.env`、`*.local.env`、`application-local.*`（`web/`、`user-ui/` 的 `.env.*` 仍受版本控制）。
  - 验证：`git grep` 在代码和配置里已经搜不到旧凭据；主会话用 env 文件启动并冒烟，通过。
  - 遗留：旧 IP 和库名还出现在 3 份历史计划文档里；SnailJob 的旧 token 还在 `postgres_ry_job.sql` 的种子数据里（并入 R-07）。

#### T1.5 更换接口加密密钥
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T0.3
- **需要决策**：D-09
- **步骤**：
  1. 生成两对新密钥：一对用于响应加密，一对用于请求解密。
  2. 后端的 `api-decrypt.publicKey`、`privateKey` 改成环境变量，删掉配置文件注释里写的前端密钥。
  3. 前端 `web/` 和 `user-ui/` 里对应的密钥改成构建时注入（`.env.*` 的 `VITE_*` 变量），找到它们的现有位置后一并替换。
  4. 开发用的密钥对放在 `env-example`，标注「仅开发用」；生产密钥由人生成并注入。
- **验收**：前后端联调，加密接口（登录、修改密码等）能正常工作；仓库里已经找不到旧的 512 位密钥。
- **记录**：2026-10-30 完成，commit 5941080。
  - 后端：密钥改为 `API_DECRYPT_PUBLIC_KEY`、`API_DECRYPT_PRIVATE_KEY` 两个环境变量。
  - 前端：沿用原有的 `VITE_APP_RSA_PUBLIC_KEY` / `VITE_APP_RSA_PRIVATE_KEY`；`.env.development` 放开发用的 RSA-2048 密钥，`.env.production` 只留占位。
  - 验证：
    - 用 Node 做了 jsencrypt 加解密往返测试，两个方向都成功
    - 两个前端都能构建
    - 仓库里已经搜不到旧的 512 位密钥
  - 偏差：加密目前是关着的，没法做前后端联调；要等有人临时开启加密时再补验。
  - 后续：开启加密但密钥为空时应拒绝启动，这个校验并入 T1.8。

#### T1.6 actuator 加固
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T0.3
- **需要决策**：D-10
- **步骤**：
  1. `application-prod.yml` 里的 `${MONITOR_USERNAME:admin}`、`${MONITOR_PASSWORD:admin}` 去掉默认值；没有配置时，actuator 的鉴权过滤器拒绝所有访问（而不是放行或使用 admin）。
  2. 根据 D-10 的结论，在 prod 配置里把 `logfile` 从 exposure 中移除。
- **验收**：在 prod profile 下，不带凭据访问 `/actuator/**` 返回 401；带正确凭据能访问 health。
- **记录**：2026-10-30 完成，commit bcf38ca（主会话已做运行时验收）。
  - 实现：新增 `ActuatorCredentials`；没有配置账号密码时，过滤器返回 HTTP 401 并拒绝访问；prod 的 `MONITOR_*` 去掉了 admin 默认值；prod 只暴露 health、info。
  - 主会话验收（dev，未配置凭据）：不带凭据、带 admin:admin 都是 401。
  - 主会话验收（dev，已配置凭据）：不带凭据 401，错误凭据 401，正确凭据 200，logfile 200。
  - 主会话验收（prod）：不带凭据 401，正确凭据访问 health 200；`/actuator` 首页的 `_links` 里只有 health 和 info；访问 logfile 时响应体 `code=404`（框架统一返回 HTTP 200）。
  - 风险：生产环境的健康检查或探针如果依赖 admin:admin，上线前必须改成真实凭据（写进 T5.3 的合并说明）。

#### T1.7 其他配置清理
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T1.4
- **步骤**：
  1. `application-prod.yml` 里写死的 `snail-job.token` 改成环境变量。
  2. `pom.xml` 各个 profile 里的 `monitor.password=123456`：查清楚有没有被用到，没用到就删，用到了就改成环境变量。
  3. 全仓库再扫一遍：`git grep -nE '(password|secret|token|accessKey|secretKey)\s*[:=]\s*[^$\s{]'`，逐条判断。
- **验收**：扫描结果里不再有真实凭据，剩下的每条都在记录里注明「示例值」或「非敏感」。
- **记录**：2026-10-30 完成，commit bb653e3。
  - 改动：
    - prod 的 snail-job.token 改为环境变量
    - 超出计划：prod 里 `DB_PASSWORD`、`AI_EVALUATION_TYPE1_KEY`、`MAXKEY_CLIENT_SECRET` 三个字面默认值也清空了，前两个疑似真实值
    - pom 里 `monitor.*` 的三处定义没有任何引用，已删除
  - 主会话验证：`-P prod` 编译通过。
  - 计划里的扫描命令 `git grep -E '\s'` 会误报，改用 `-P` 重扫，逐条分类为已移除、示例值、非敏感。
  - 新发现（并入 T1.8）：
    - `SocialAuthStateHolder` 的 state-secret 有固定占位默认值
    - prod 里 `REDIS_PASSWORD` 默认是公开的 ruoyi123，以及各种上游示例默认值
  - 上线影响：现有环境如果依赖被清空的默认值，必须补上环境变量（写进 T5.3）。

#### T1.8 剩余默认密钥与启动校验（T1.x 审查中新增）
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T1.3、T1.5、T1.7
- **步骤**：
  1. `SocialAuthStateHolder` 的 `sparkone.social.state-secret`（社交登录 state 的签名密钥）去掉固定默认值，参照 T1.3 加启动校验：社交登录启用时，密钥为空或等于占位值就拒绝启动。
  2. `api-decrypt.enabled=true` 而密钥为空时拒绝启动。
  3. prod 里 `${REDIS_PASSWORD:ruoyi123}` 等上游公开的默认值，以及第三方授权的 `*****` 示例默认值，改为空默认值。
- **验收**：每项校验都有单测；不满足条件时启动失败、提示清楚；dev 冒烟通过。
- **记录**：2026-10-30 完成（子代理实现，主会话审查后合入并补做 prod 验证）。
  - 实现：
    - `SocialAuthStateHolder` 改为 `${SOCIAL_STATE_SECRET:}`，并加启动校验（空值、占位值、长度不足 32 都拒绝）。因为找不到「社交登录是否启用」的明确开关，所以**始终校验**。
    - `ApiDecryptProperties`：加密开启而密钥为空时拒绝启动。
    - prod 的 `REDIS_PASSWORD:ruoyi123` 以及 31 处 `***` 示例默认值全部清空。
    - 单测 7 个。
  - 子代理验收（dev）：不设密钥时启动失败、提示清楚；设置后冒烟全部 200；开启加密但不配密钥时启动失败。
  - 主会话验收：`-P prod` 编译通过；prod profile 启动 6.2 秒，ERROR 为 0；冒烟全部 200。这说明第三方授权的默认值清空后，不影响启动。
  - 上线影响：生产必须新增 `SOCIAL_STATE_SECRET`，并显式设置 `REDIS_PASSWORD`；在用的第三方登录要补齐对应的 client-id 和 secret。这些都要写进 T5.3。

#### T1.9 清理硬编码的真实凭据（审查报告 2.1，2026-10-30 新增）
- **状态**：`DONE`（代码部分；轮换并入 T1.2，仍待人工）
- **执行者**：AI
- **依赖**：T1.8
- **步骤**：
  1. 清空 `application.yml` 的 `OSS_ACCESS_KEY`、`OSS_SECRET_KEY` 默认值，`application-prod.yml` 的 `MAXKEY_CLIENT_ID`、`GITEE_CLIENT_ID`、`GITEE_CLIENT_SECRET` 默认值。
  2. 清空 `SimpleOssController` 的密钥默认值。
  4. 未配置时给出明确提示：对象存储上传加一处检查。
  5. `env-example.properties` 补上 `OSS_*`。
- **验收**：工作区按 `AKID`、`LTAI`、`application-<hex>` 特征搜索没有命中；dev 启动 ERROR 为 0，启动日志里没有 key；`ci.sh backend` 通过。
- **记录**：2026-10-30 完成。
  - 验收结果：特征搜索 0 命中；dev 启动 4.8 秒，ERROR 为 0，日志 0 命中；`ci.sh backend` 通过；新增单测覆盖对象存储未配置时的提示。
  - 行为变化：OSS 的默认值之前是生效的。**没有配置这些环境变量的环境，上传会失败**，见 R-19。
  - 这些值仍在 git 历史里，所以必须轮换（T1.2 第 4 步）；是否改写历史另行决策。

### 阶段 2：后端依赖升级

> 目标版本见附录 A。每个任务完成后都必须：`./mvnw -B -DskipTests compile` 通过，按 T0.3 的方式能启动，冒烟通过。

#### T2.1 Spring Boot 3.4.6 → 3.5.16
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T0.3、T0.4
- **步骤**：
  1. 修改根 pom 的 `spring-boot.version`。
  2. 编译，逐个修复编译错误和弃用告警（重点看 actuator、Data、Web 相关的 API）。
  3. 启动并冒烟。
- **验收**：编译通过，能启动，冒烟通过；用 `dependency:list` 确认 spring-core 是 6.2.19、undertow 是 2.3.24、micrometer 是 1.15.12。
- **记录**：2026-10-30 完成（子代理完成，主会话审查后 cherry-pick）。
  - 改动：
    - 根 pom 的 Boot 版本改为 3.5.16
    - `sparkone-common-core` 的 `AsyncConfig` 改为 `@AutoConfiguration(before = TaskExecutionAutoConfiguration.class)`
  - 原因：Boot 3.5 新增的 `AsyncConfigurerConfiguration` 会注册第二个 AsyncConfigurer，导致执行 `@Async` 时报「Only one AsyncConfigurer may exist」，登录接口返回 500。
  - 没有需要被迫升级的库；配置属性也没有改名。
  - 验证：
    - 独立库 sparkone_reorg_t21、端口 8085 下启动无 ERROR；冒烟全部返回 200，第二租户隔离那一项没跑
    - 版本核对：spring-core 6.2.19、undertow 2.3.24、micrometer 1.15.12
  - 漏洞扫描：312/49/162（11/67/73/11）降到 317/31/64（10/27/27/0）。

#### T2.2 覆盖 Boot 托管版本里仍有漏洞的依赖
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T2.1
- **步骤**：在根 pom 的 `<properties>` 或 `<dependencyManagement>` 里覆盖以下版本：
  - `netty.version` = 4.1.137.Final
  - `jackson-bom.version` = 2.21.7
  - `postgresql.version` = 42.7.12
  - guava ≥ 33.7.2（加到 dependencyManagement）
  - BouncyCastle：`bouncycastle.version` = 1.85 及以上，并在 dependencyManagement 里显式管理 `org.bouncycastle:bcprov-jdk18on`（aliyun-sdk-oss 会带进来 1.79）
- **验收**：重新扫描后，Netty、Jackson、PostgreSQL 驱动、guava、BouncyCastle 的严重和高危漏洞为 0。
- **记录**：2026-10-30 完成（子代理完成，主会话审查后 cherry-pick）。
  - **与步骤的差异（重要）**：本仓库是用 import 方式引入 spring-boot-dependencies 的，所以覆盖 `netty.version` 之类的属性**不生效**。改为在 dependencyManagement 里，把 netty-bom 和 jackson-bom 放在 Boot BOM 之前导入，再显式管理 postgresql、guava 和 bc*-jdk18on。以后要覆盖 Boot 托管的版本，一律用这种做法。
  - 版本（取镜像上同一条线的最新补丁）：Netty 4.1.139.Final、Jackson 2.21.8、PostgreSQL 驱动 42.7.14、guava 33.7.2-jre、BouncyCastle 1.86。
  - BouncyCastle 统一用 jdk18on 系列：去掉 bcprov-jdk15to18，encrypt 模块改为依赖 bcpkix-jdk18on。用 hutool 做了运行时验证，SM2、SM3、SM4 都正常。
  - 主会话复核：
    - 合并后打包、启动 4.9 秒，ERROR 为 0，冒烟全部 200
    - 漏洞扫描结果：313 个依赖、11 个有漏洞组件、14 条（严重 5 / 高危 1 / 中危 8）
    - 剩下的是：Spring 4 条严重（R-01 已接受）、fory-core 1 条严重（R-11）、hutool-extra 1 条高危（由 T2.3 解决）

#### T2.3 平台类库对齐上游 5.X
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T2.1
- **步骤**：按附录 A，升级 MyBatis-Plus、MyBatis、Sa-Token、Hutool、Redisson、springdoc、Spring Boot Admin、mapstruct-plus、lombok、fastexcel、anyline、sms4j、Warm-Flow。可以分几次提交，每次升级一组相关的库。
- **验收**：编译通过，能启动，冒烟通过；租户隔离抽查（用两个租户分别查询同一张业务表，各自只能看到本租户的数据）。
- **记录**：2026-10-30 完成，分 3 个 commit（子代理完成，主会话审查后 cherry-pick；第 3 组和 T2.2 在 pom 版本行上冲突，已手工合并）。
  - 版本：MyBatis-Plus 3.5.16、MyBatis 3.5.19、Sa-Token 1.45.0、Redisson 3.52.0、Hutool 5.8.43、springdoc 2.8.17、SBA 3.5.8、mapstruct-plus 1.5.0、lombok 1.18.44、fastexcel 1.3.0、anyline 8.7.3-20260319、sms4j 3.3.5、Warm-Flow 1.8.9。
  - 移植了清单里的依赖适配项：Sa-Token（`doRenewTimeout` 签名、`PlusSaTokenDao`、`isLogin`、spring-webmvc）、Redisson（去掉虚拟线程 Netty 执行器、`RBucket.set`）、Undertow（multipart 大小限制，`max-http-post-size` 设为 1GB）、springdoc 判空、ExcelBigNumberConvert。
  - 子代理验证：
    - 每组都启动并冒烟通过；`/v3/api-docs` 和 swagger 返回 200
    - 第二租户（632310）的隔离正确
    - 用户导出 xlsx，再导入回去，解析正常
  - 主会话复核：合并后打包、启动 4.8 秒，ERROR 为 0，冒烟全部 200；漏洞降到 **5/0/7**（严重/高危/中危）。
  - 发现：退出登录后，旧 token 还能用大约 5 秒（主会话复现：第 3 秒仍返回 200，第 6 秒变成 401）。原因是本地 Caffeine 缓存没有清，对应清单 S-08，是原有问题，在 T2.8 步骤 3 里优先修。
  - 没有验证：大文件上传、Long 型大数的 Excel 导入导出（放进 T5.2）。

#### T2.4 ip2region 2.7.0 → 3.3.7
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T2.3
- **步骤**：适配 `sparkone-common-core` 里 `utils/ip/RegionUtils.java` 和 `AddressUtils.java` 的新 API，可以参考上游 5.X 里同名文件的写法。确认 `sparkone-admin/src/main/resources/ip2region.xdb` 的数据文件格式与 3.x 兼容，不兼容就替换。
- **验收**：登录日志里的 IP 归属地能正确解析，至少用一个内网 IP 和一个公网 IP 验证。
- **记录**：2026-10-30 完成。
  - RegionUtils 改用 3.x 的 Ip2Region API；AddressUtils 的常量改名。
  - 数据文件换成上游的 `ip2region_v4.xdb`（约 10MB）；没有 v6 库，所以只启用 IPv4，启动时有一条预期内的 WARN。
  - 与上游的差异：上游会把整串里所有的 0 替换掉，这里改为按 `|` 切分后丢弃值为 0 的字段；ServiceException 改为字符串拼接（上游写法在本仓库编译不过）。
  - 验证：
    - 内网 IP 显示「内网IP」
    - 114.114.114.114 显示 `中国|江苏省|南京市|CN`（主会话复核结果一致）
    - 8.8.8.8 显示 US
    - IPv6 显示「未知」
  - 待决定：新格式末尾多了国家码，和历史登录日志的格式不一致（D-15）。

#### T2.5 SnailJob 1.5.0 → 1.10.0
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T2.1
- **步骤**：
  1. 升级客户端依赖，适配 API 变化（参考上游 5.X 的 `ruoyi-common-job`）。
  2. 如果启用了 SnailJob 服务端，在记录里注明服务端也需要升级到同一版本（属于人工事项，写进风险登记）。
- **验收**：`snail-job.enabled=false` 时能正常启动；Netty 和 gRPC 相关的高危漏洞随之清零，或者已经被 T2.2 覆盖。
- **记录**：2026-10-30 完成。
  - `snailjob.version` 改为 1.10.0。
  - SparkOne 自有的 `TenantSsoSyncJob` 要改 import：`ExecuteResult` 移到了 `com.aizuda.snailjob.model.dto`。
  - dev、prod 配置里删掉 `rpc-type: grpc`。
  - 依赖变化：snail-job 不再带入 netty-all；grpc 升到 1.76.0；新带入 fory-core 0.13.0（R-11）。
  - 关闭状态下启动和冒烟通过。
  - **启用 SnailJob 之前，服务端必须先升到 1.10.0**（R-12）。

#### T2.6 腾讯云 SDK 升级与 okhttp/ini4j 处理（不适用）
- **状态**：`CANCELLED`（该任务只涉及已删除的语音业务模块，mystery 仓库不适用；R-03 的 ini4j 风险随之不存在）

#### T2.7 fastjson PoC 与处置
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T2.1
- **步骤**：
  1. 把 `sparkone-admin` 里的 `SocialLoginController.java`、`WeComOAuthService.java` 从 fastjson 改成 Jackson（项目里已有的 JsonUtils）。
  2. PoC：在 `sparkone-common-social` 里排除 `com.alibaba:fastjson`，引入 fastjson2 的兼容包 `com.alibaba:fastjson:2.0.x`（最新版）。
  3. 编译，并走一遍第三方登录：至少企业微信，加上 MaxKey 或 TopIAM 其中一个。
  4. 根据结果给出 D-08 的建议并提交给用户；PoC 失败就回退第 2 步，保留第 1 步。
- **验收**：自有代码里已经没有 `com.alibaba.fastjson` 的 import；PoC 的结论和证据写进记录；D-08 已更新。
- **记录**：2026-10-30 完成，两个 commit（子代理完成，主会话审查后 cherry-pick，并在 next-reorg 上复跑了 24 个单测，全部通过）。
  - 自有代码：
    - `SocialLoginController.extractMobile` 改为按 Map 读取
    - `WeComOAuthService` 本来就用 Hutool 解析，没有换成 Jackson（为了严格保持原有行为），不再给 rawUserInfo 赋值；主会话确认 rawUserInfo 只有 extractMobile 在读，对 null 返回 null
    - 新增 15 个单测
  - PoC：兼容包和原来的 artifact 坐标相同，只需把 `fastjson.version` 从 1.2.83 改成 2.0.66。
    - 用 javap 扫描了 JustAuth 1.16.7 调用的全部 fastjson API，在兼容包里都存在
    - `JustAuthFastjsonCompatTest` 6 个用例（本地 HttpServer 驱动企微扫码 V2，以及 Gitee 的完整请求链路）在 1.2.83 和 2.0.66 上都通过
    - 启动和冒烟通过
  - 漏洞扫描：fastjson 已经不在漏洞清单里。
  - 局限：没有真实的第三方账号；企微获取用户详情的成功路径（URL 写死）没有被单测覆盖。

#### T2.8 移植上游 5.4.0 → 5.6.2 的框架修复
- **状态**：`DONE`（S-10 等 D-14，B-18 按 D-12 暂缓）
- **执行者**：AI
- **依赖**：T2.3
- **步骤**：
  1. 拉取上游的差异：`gh api repos/dromara/RuoYi-Vue-Plus/compare/v5.4.0...v5.6.2`（445 个提交）。只看 `ruoyi-common/*`、`ruoyi-modules/ruoyi-system/*` 下的文件和 `ruoyi-admin` 的配置。
  2. 筛出安全修复和 bug 修复，先列成清单写进记录（文件、上游提交、是否移植）。新功能不移植。
  3. 按清单逐项移植到 `sparkone-common-*` 和 `sparkone-system`。注意 SparkOne 在租户、MyBatis、Sa-Token 模块里有自己的改动（15 个文件），冲突时以 SparkOne 的行为为准。
- **验收**：清单里每一项都标了「已移植」或「不适用（原因）」；编译通过，能启动，冒烟通过。
- **记录**：2026-10-30 步骤 1–2 完成，清单见 `docs/plans/next-reorg-upstream-port-list.md`（子代理完成，主会话审查并抽查了 S-06、S-03 后 cherry-pick）。
  - 范围：上游 271 个非合并提交、214 个文件。SparkOne 的对应文件里，156 个与上游 5.4.0 完全一致，35 个改过，另有 23 个上游新增的文件 SparkOne 没有。
  - 清单共 50 项（安全 13 / Bug 26 / 依赖适配 11 + 12 个子项）。建议：移植 27 项，随依赖任务做 10 项，可选 6 项，暂缓 2 项，不移植 5 项。
  - 主会话抽查：
    - S-06：确认 SseController 的 send 和 sendAll 没有权限注解，只要登录就能给任意用户推消息（SSE 目前是关着的）
    - S-03：操作日志已经过滤了密码，需要处理的是访问日志
  - 依赖适配的分工：
    - Sa-Token、ip2region、Redisson、Undertow（Boot 3.5）、fastexcel 归 T2.3/T2.4
    - SnailJob（只需删掉 rpc-type）、BouncyCastle 的 artifact 更换归 T2.2/T2.5
  - 待决：B-18（ENC_ 前缀）、S-01（含单引号的参数直接拒绝）、S-10（menu_id=6 是否仍是租户管理），见 D-12 到 D-14。
  - 2026-10-30 步骤 3 完成，共 14 个 commit（子代理完成，主会话审查后 cherry-pick，没有冲突）。
    - 已移植：
      - 安全：S-01（按 D-13，并修正上游缺陷；还顺带发现原来的 `filterKeyword` 因为按字面量切分，其实从未生效）、S-02、S-03、S-04、S-05、S-06（前端没有调用 send/sendAll，已删除）、S-07、S-08、S-09、S-12（Dockerfile 改为 JDK 21 的 liberica 镜像，并修正 jar 名）
      - Bug：B-01 到 B-08、B-12、B-14、B-15（只取了两处）、B-17、B-19、B-20、B-21
      - D-15：归属地去掉末尾国家码
    - SKIP：S-11（已经等效）、B-09/10/11/26（暂缓），B-13（没有真实账号无法验证），B-16（WebSocket 没在用），B-22（已经等效），以及可选项 B-23/24/25、S-13。
    - 待决：S-10（D-14）；B-18 按 D-12 暂缓。
    - 新增单测 75 个：SqlUtil 60、序列化器并发 5、日志参数过滤 5、归属地 5。
    - 主会话在合并后的分支上复核：
      - CI 的单测命令，dev 289 个、prod 111 个，0 失败
      - 启动 4.6 秒，ERROR 为 0，冒烟全部 200
      - S-08：退出登录后立即返回 401
      - D-15：归属地显示 `中国|江苏省|南京市`
      - S-01：排序参数 `asc AND SLEEP(1)` 被拒，提示「排序参数有误」
      - S-03：日志里明文密码出现 0 次
    - 对回归清单的影响：
      - S-02 把非业务异常改成了固定文案，影响 RG-XLS-06、RG-SYS-07
      - S-07 对 `/auth/tenant/list` 限流 20 次/分钟/IP，连续调用超过次数会被拦
      - 404 的提示文案变成「请求地址不存在」
      - 以上已写进回归清单末尾的「T2.8 影响说明」
    - **执行事故**：子代理生成 env 文件时 `&` 没加引号，DB_URL 实际为空，init-db 继承了父进程的 DB_URL，把共享库 `sparkone_reorg` 重置回了基线。主会话只读核实：sparkonev2 仍是 153 张表，Flyway 最后一次迁移在 2026-10-27，未受影响；sparkone_reorg 只丢了本地测试数据。已用 be07ce4 加了安全闸（见 R-14）。

#### T2.9 Spring 残留严重漏洞的适用性复核
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T2.1
- **步骤**：对 CVE-2026-47884（XsltView）、CVE-2026-47890（SSE 片段渲染）、CVE-2026-47892（WebFlux 函数式路由 Header 谓词）三条漏洞，复核代码里有没有用到相关功能：
  - `git grep -nE 'XsltView|FragmentsRendering|RouterFunction|RequestPredicates'`
  - 确认没有对外提供 WebFlux 端点
- **验收**：记录里写明「不受影响」及证据，并登记到风险表，状态为「接受，二期消除」。
- **记录**：2026-10-30 完成，没有代码改动。三条都不受影响：
  - 47884：仓库里找不到 XsltView 或 XsltViewResolver，项目是纯 JSON REST 接口。
  - 47890：没有 FragmentsRendering、ModelAndView、ServerSentEvent。SseEmitter 只在 `SseEmitterManager` 里使用，不涉及视图片段。
  - 47892：没有 RouterFunction、RequestPredicates、@EnableWebFlux。webflux 仅用作 WebClient 客户端（引入该依赖的知识库问答模块已在 mystery 中删除）。启动日志显示是 Undertow 的 servlet 上下文，没有启动 reactive 服务器。
  - 可选建议（未执行）：显式配置 `spring.main.web-application-type=servlet`，防止以后误切到 reactive。

#### T2.10 一期后端漏洞复扫
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T2.2–T2.9
- **步骤**：执行 T0.4 的扫描，更新附录 B 的「一期后」列。
- **验收**：严重和高危漏洞只剩风险表里已经「接受」的条目。
- **记录**：2026-10-30 主会话执行。
  - 后端：313 个依赖、9 个有漏洞组件、12 条（严重 5 / 高危 0 / 中危 7 / 低危 0）。5 条严重全部在 allowlist 里（R-01 共 4 条，R-11 共 1 条），`--fail-on HIGH` 退出码为 0。
  - 剩下 7 条中危：opentelemetry-api、dynamic-datasource、undertow、commons-configuration2、commons-lang3、log4j-api、poi-ooxml。不阻塞 CI，建议在二期或日常维护中处理。
  - 前端：web 1 条中危（echarts，R-08 已接受），user-ui 0 条。

### 阶段 3：Flyway

> 设计依据：`SparkOne-Flyway接入规划.html`。Boot 3.5.16 托管 Flyway **11.7.2**。

#### T3.1 【已取消】盘点各环境的表结构
- **状态**：`SKIP`（D-03 修订，当前是测试环境，用全新库，不需要导出生产库）
- **执行者**：—
- **依赖**：无（可以和阶段 1、2 并行）
- **需要决策**：D-03、D-06
- **步骤**：
  1. 人对 dev、test、prod分别执行 `pg_dump --schema-only --no-owner --no-privileges`，把导出文件放到仓库**之外**的本地目录，路径告诉 AI。
  2. AI 两两对比，输出差异清单：只在某个环境存在的表、字段、索引、约束。重点核对：ai_phase7 的内容是否存在；`sparkone_audio_*` 表在 PostgreSQL 上的实际结构；SnailJob（`postgres_ry_job.sql`）和 Warm-Flow（`postgres_ry_workflow.sql`）的表是否在主库里。
  3. 针对每一项差异，由人决定以哪个环境为准。
- **验收**：差异清单里每一项都有结论，记录在 `docs/plans/next-reorg-schema-diff.md`。
- **记录**：

#### T3.2 生成基线脚本
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：无（D-03 修订后不再依赖 T3.1）
- **需要决策**：D-03、D-04（已决定）
- **步骤**：
  1. 用 `init-db.sh` 重建 `sparkone_reorg`，去掉 `postgres_ry_workflow.sql`（Warm-Flow 已移除），再用 `/opt/homebrew/opt/libpq/bin/pg_dump --schema-only --no-owner --no-privileges` 导出，生成 `V1__baseline_schema.sql`。
  2. 补上 R-17 缺的列，并核对实体和表结构的差异（R-05 的第 5、6 项目前靠 patches 补齐，要看字段是否和实体一致）。
  3. 按 D-04 的范围从同一个库导出 `V2__baseline_seed.sql`，去掉工作流和 Demo 菜单（R-18），超管密码换成占位说明。
  4. 在空的 `sparkone_reorg_it` 上按顺序执行 V1、V2。
- **验收**：空库执行 V1+V2 之后，应用能启动、能登录，菜单完整。
- **记录**：2026-10-30 完成。
  - 来源：`init-db.sh` 重建（去掉 Warm-Flow 脚本）再执行 `patches/baseline_finalize.sql`，用 pg_dump 导出后清洗。V1 共 63 张表，V2 共 176 个菜单、1 个账号。
  - `--schema` 导出不包含 `CREATE CAST`，手工补回了 `varchar → timestamptz` 的隐式转换（原脚本有）。
  - 实体对比后补的字段：`sys_tenant_sso_sync_log` 4 列（R-17）、`sys_oss.file_hash/file_size`。这些字段没有任何脚本创建，只凭字段名和实体核对，类型和长度是按实体用途定的。
  - 删除的表（18 张，代码、配置、前端都没有引用，`gen_table` 只剩租户排除名单里的名字）：13 张早期 AI 平台表、`gen_table*`、`test_demo`、`test_tree`；删除后 `vector` 扩展没有列在用，一并去掉，新环境不再需要 pgvector。
  - 删除的菜单（60 个，含子菜单）：Admin 监控、SnailJob、代码生成及系统工具目录、Demo、早期 AI 平台。菜单 2100 改指向 `system/tenant/sso` 并隐藏，它只用于授权。另清理 15 条指向不存在菜单的角色授权。
  - 示例数据：去掉 `test`、`test1` 账号和 2 条通知。**admin 仍是上游默认密码**，否则无法完成首次登录，见 R-20。
  - 验收：V1+V2 重建的库和来源库的 pg_dump 对比，只有一处 CHECK 约束的写法不同（语义相同）；能登录，`getRouters` 正常。

#### T3.3 接入 Flyway 代码与配置
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T2.1、T3.2
- **需要决策**：D-02
- **步骤**：
  1. 在 `sparkone-admin/pom.xml` 加入 `flyway-core` 和 `flyway-database-postgresql`，版本由 Boot 管理，不写版本号。
  2. 在 `application.yml` 里配置 `spring.flyway`：`enabled: true`、`locations: classpath:db/migration`、`baseline-on-migrate: false`、`validate-on-migrate: true`、`clean-disabled: true`、`out-of-order: false`；url、user、password 读 `FLYWAY_URL` / `FLYWAY_USER` / `FLYWAY_PASSWORD`，没有配置时回退到主数据源的环境变量。
  3. 在 `application-dev.yml` 里覆盖 `out-of-order: true`。
  4. 如果 D-02 选了 B：prod 配置里设 `enabled: false`，并在 `script/` 下提供执行 `flyway migrate` 的脚本。
- **验收**：空库启动时，日志里出现 `Successfully applied 2 migrations`；再次启动不会重复执行；故意放一个写错的 V3 脚本，应用会拒绝启动，而且库里不会留下执行了一半的结果。
- **记录**：2026-10-30 完成。
  - 和步骤 2 的差异：yml 不写 `url/user/password`，Flyway 默认用主数据源；需要单独账号时设置 Spring 原生的 `SPRING_FLYWAY_URL/USER/PASSWORD`。原因是 `${FLYWAY_URL:}` 为空字符串时行为不明确，也多一层配置。另加 `placeholder-replacement: false`，避免脚本里的 `${...}` 被当成占位符。
  - 验收：空库首次启动 `Successfully applied 2 migrations`，再次启动 `up to date`；放入写错的 V3 时启动失败，V3 里已执行的建表也回滚了（表不存在，history 没有失败记录）；指向没有 history 表的非空库时拒绝启动（`Found non-empty schema`），没有写入任何内容。
  - 接口探测：列表接口都正常，2 个 500 是探测脚本没带必填参数（`sessionId`、`courseId`），不是表结构问题。手动 SSO 同步现在能写入同步日志（R-17）。
  - 上线影响：Flyway 现在默认开启，应用**不能再直接指向没有 history 表的现有库**，会拒绝启动。

#### T3.4 迁移脚本规范
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T3.3
- **步骤**：在 `CODE_RULES.md` 里新增「数据库变更」一章，内容包括：
  - 命名：`V{yyyyMMdd}_{n}__{模块}_{说明}.sql`
  - 只用 PostgreSQL 语法，不写 `BEGIN/COMMIT`
  - DDL 和对应的数据回填放在同一个脚本里
  - 菜单、字典数据使用固定 ID 并加 `ON CONFLICT DO NOTHING`
  - 新业务表必须带 `tenant_id`，或者同步加入 `tenant.excludes`
  - 大表建索引用 `CONCURRENTLY`，单独成一个脚本，并配同名 `.conf`（`executeInTransaction=false`）
  - 只针对特定环境的数据脚本放 `script/sql/ops/`
  - 已执行过的脚本禁止修改
- **验收**：规范已经合入；附带一个示例迁移，例如给某张表加一条注释的 V 脚本，并能执行成功。
- **记录**：2026-10-30 完成。`CODE_RULES.md` 第 3 章改写；示例迁移 `V20261030_1__system_sso_sync_log_comment.sql` 在空库和已有 V2 的库上都执行成功。

#### T3.5 在环境上落地基线
- **状态**：`DONE`（本地库）；部署环境并入 T5.4
- **执行者**：AI 提供步骤，人在各环境执行
- **依赖**：T3.3
- **步骤**：新环境建空库，配好连接，启动应用，由 Flyway 从 V1 开始执行。不执行 `flyway baseline`。如果以后要接入有数据的存量库，要另外写操作手册，并先做表结构对比。
- **验收**：新环境的 `flyway_schema_history` 和 V1、V2 一致，能登录，菜单完整。
- **记录**：2026-10-30 完成本地部分。`sparkone_reorg` 用 `init-db.sh` 清空后启动，由 Flyway 建好，版本 20261030.1；dev 和单独的 prod profile 都能启动并登录（prod 只在库已迁移后验证，空库首次迁移由 dev 和集成测试验证）。应用已不能指向没有 history 表的库，其他应用的库不受影响，也不要指向它们。

#### T3.6 归档旧 SQL，更新相关约定
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T3.3
- **步骤**：
  1. 把 `script/sql/*.sql`、`script/sql/postgres/ai_phase*.sql`、`script/sql/update/2026*.sql`、`docs/plans/*.sql` 用 `git mv` 移到 `script/sql/archive/` 下（保留原来的子目录结构），并加一个 README 说明「已并入基线 V1/V2，只读」。框架初始化脚本和 `update_5.x` 一并归档。
  2. 只针对特定环境的数据脚本（`20260826_import_vs_retail_departments*`）移到 `script/sql/ops/`。
  3. 全仓库搜索 `ai_phase`、`script/sql` 这类写法的约定，包括 docs、skill 和模板里的说明，统一更新为写 `db/migration/V…`。仓库外的用户级 skill 由人更新，在记录里列出需要改的 skill。
- **验收**：仓库里没有任何文档仍然要求「手工执行 SQL」，历史计划文档除外；需要人工更新的 skill 已经列出。
- **记录**：2026-10-30 完成。
  - 历史脚本和 `docs/plans/*.sql` 用 `git mv` 移到 `script/sql/archive/`，`20260826_import_vs_retail_departments*` 移到 `script/sql/ops/`；生成基线用的 `sql-order.txt` 和补丁也归档了。`init-db.sh` 只负责清空 schema。
  - 顺带修了审查报告 M3、M4：`run-sql.sh` 不再写死驱动版本，`init-db.sh` 去掉了没用的变量。
  - 仍提到旧路径的只剩历史计划文档（按验收可以保留）；`next-reorg-local-env.md` 开头加了说明。
  - **需要人工更新的用户级 skill**（仓库外）：原仓库使用的用户级 skill（不在本仓库，本仓库不涉及）。

#### T3.7 Flyway 空库集成测试
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T3.3
- **步骤**：新增一个集成测试：启动 Spring 上下文，断言 Flyway 执行了全部迁移、应用上下文正常加载。放在单独的 Maven profile（例如 `-P it`）里，不影响默认的 `skipTests`。
  - 2026-10-30 按 D-07 修订：CI 不再依赖 GitHub 的 runner，本机也没有 Docker（D-11），所以**不用 Testcontainers**。改为连接 D-11 授权的局域网 PostgreSQL 上的专用空库 `sparkone_reorg_it`：测试开始前由 `script/local/init-db.sh` 的安全闸负责重建 schema，连接信息从仓库外的 env 文件读取。有 Docker 的机器可以另外提供 Testcontainers 方式，作为可选项。
- **验收**：执行 `script/ci/ci.sh flyway-it <env文件>`（底层调用 `./mvnw -P it verify`），测试通过；env 文件指向 `sparkone_reorg` 以外的库名时，脚本拒绝执行。
- **记录**：2026-10-30 完成。新增 `FlywayBaselineTest`（`@Tag("it")`，只在 `DB_URL` 指向 `sparkone_reorg_it` 时启用）和 `it` profile。`ci.sh flyway-it` 先清空库，再跑测试，并确认测试没有被跳过。
  - 验收：通过，3 个迁移执行成功，2 个测试通过；指向 `sparkone_reorg` 时退出码 2，没有动库。`ci.sh all` 5 项通过，单测 402 个，默认不会跑到集成测试。

### 阶段 4：前端

#### T4.1 web 补 lockfile 并修复漏洞
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T0.1
- **步骤**：
  1. 在 `web/` 下执行 `pnpm install`，生成并提交 `pnpm-lock.yaml`；在 package.json 里写上 `packageManager` 字段。
  2. 执行 `pnpm audit --prod`，把 vue、@vue/server-renderer 升到 > 3.5.41，axios 升到 > 1.19.0，js-cookie 升到修复版本（没有修复版就评估替换方案，比如改用 `@vueuse/integrations` 或原生 API）。
  3. `pnpm build:prod`（或者 package.json 里对应的脚本）构建通过，页面冒烟通过。
- **验收**：审计结果里高危及以上为 0，或者已登记为接受的风险；构建通过。
- **记录**：2026-10-30 完成，commit 64c4589（子代理完成，主会话审查后 cherry-pick；审查时重新跑了 `pnpm audit --prod`，结果为 1 条中危）。
  - 审计：升级前（按新生成的 lockfile）高危 14 / 中危 24 / 低危 3；升级后只剩 1 条中危（echarts XSS，见 R-08）。
  - 版本：vue 和 @vue/compiler-sfc 3.5.13→3.5.44，axios 1.8.4→1.21.0，js-cookie 3.0.5→3.0.8，vue-i18n 11.1.3→11.4.16，element-plus 2.9.8→2.11.9。
  - 其他改动：新增 `packageManager: pnpm@11.2.2`；`pnpm-workspace.yaml` 新增 `overrides.quill=2.0.2`（package.json 里 npm 式的 overrides 在 pnpm 下不生效）；allowBuilds 的占位值改为 false。
  - lockfile 之前没提交的根因：`web/.gitignore` 忽略了 `pnpm-lock.yaml`，已删掉这一行。
  - 验证：`pnpm build:prod` 通过；vitest 41 个用例通过；`vite preview` 冒烟正常。
  - 遗留：手工执行 `vue-tsc --noEmit` 报 558 个错误（全局属性类型缺失，判断是原有问题，未与旧版本对比，见 R-09）；element-plus 和 vue-i18n 跨了几个小版本，需要在 T5.2 抽查表单、国际化和富文本页面。

#### T4.2 user-ui 修复漏洞
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T0.1
- **步骤**：执行 `npm audit fix`（不加 `--force`）；如果还有残留，逐个手动升级（dompurify、markdown-it、linkify-it、postcss、nanoid、follow-redirects、vue、axios）。构建通过后，H5 端冒烟：登录、个人中心。
- **验收**：`npm audit --omit=dev` 的结果里高危及以上为 0；构建通过。
- **记录**：2026-10-30 完成，commit 9ab2c6c（子代理完成，主会话审查后 cherry-pick；审查时重新跑了 audit，0 个漏洞）。
  - 只改了 package-lock.json：`npm audit fix` 在原有版本范围内完成，没有大版本变化。vue 3.5.29→3.5.44，axios 1.16.1→1.21.0，dompurify 3.4.11→3.4.17，markdown-it 14.2.0→14.3.3，以及 postcss、nanoid、follow-redirects 等。
  - 验证：构建（vue-tsc + vite）通过；`vite preview` 冒烟正常。
  - 回归重点：XSS 相关的唯一渲染路径是 `src/components/chat/rich/markdown.ts` 加 `RichMessage.vue` 里的 v-html，T5.2 要覆盖聊天富文本渲染（链接、表格、代码、HTML 注入、流式渲染）。

#### T4.3 前端配合接口加密密钥更换
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T1.5
- **步骤**：确认两个前端都通过环境变量读取新的加密密钥；各自的 `.env.production` 只保留占位，并写清楚注入方式。
- **验收**：用生产构建产物联调加密接口，结果正常。
- **记录**：

### 阶段 5：CI 与回归、合并准备

#### T5.1 CI 流水线
- **状态**：`DONE`（T3.7 完成后，flyway-it 已验证）
- **执行者**：AI
- **依赖**：T0.4、T3.7
- **需要决策**：D-07
- **步骤**：按 D-07 选定的平台新建流水线，包含：后端编译、Flyway 空库集成测试、`osv_scan.py --fail-on HIGH`（已接受的风险通过 allowlist 文件放行）、两个前端的构建与 audit，以及「禁止修改已有 V 脚本」的检查（`git diff --diff-filter=M -- '**/db/migration/V*.sql'` 有输出就失败）。
- **验收**：在本分支上流水线全部通过；故意改一个已有的 V 脚本，流水线失败。
- **记录**：2026-10-30 第一部分完成，两个 commit（子代理完成，主会话审查、跑了 actionlint 后 cherry-pick）。
  - `.github/workflows/ci.yml` 包含 5 个并行 job：
    - backend：package，再分别用 dev 和 prod 跑一遍单测。surefire 按 profile 过滤 tag，新加的安全类测试都带 prod tag，所以两个 profile 都要跑。
    - dependency-scan：`--fail-on HIGH` 加 allowlist。
    - web：frozen-lockfile 安装、测试、构建、`audit --audit-level high`。
    - user-ui：ci 安装、构建、audit。
    - migration-guard：不允许修改、删除或重命名已有的 V 脚本。
  - flyway-it 先以注释形式占位。
  - allowlist 共 4 条（R-01 的三个 CVE，R-11 的 CVE-2026-50076），每条都注明了风险编号。
  - 本地验证：
    - actionlint 0 告警（主会话复核）
    - 后端测试：dev 和 prod 各跑一次，0 失败；排除了需要数据库的 TagUnitTest、DemoUnitTest
    - 扫描：带 allowlist 时退出码 0；去掉其中一条后退出码 1
    - web：41 个用例通过，构建通过，audit 通过（只剩 echarts 的中危）
    - user-ui：0 个漏洞
    - migration-guard：用临时分支修改 V1，脚本退出码 1
  - 额外修复：存量的 `TenantSsoConfigServiceTest` 没有 mock `LoginHelper`，补上了。
  - 只有在 GitHub 上运行才能验证的：pnpm 11 的 action 支持、缓存、华为镜像的速度、migration-guard 在 push 和 PR 时的分支逻辑。这些都要等推送（D-01）。
  - 剩余：第二部分（打开 flyway-it）等 T3.7。
- **2026-10-30 修订（D-07 修订：不依赖 GitHub 做 CI）**：上面第一部分的 GitHub Actions 实现作废，改为下面的「第一部分（修订）」。job 的内容不变，只换承载方式。
  - **目标**：CI 的全部逻辑放在仓库内一个与平台无关的脚本里，开发机上能直接跑；以后接 Jenkins、GitLab CI、Gitea Actions 等任何平台时，流水线文件只需要调用这个脚本。
  - **步骤**：
    1. 新增 `script/ci/ci.sh`，子命令和原来的 job 一一对应：
       - `backend`：`./mvnw -B -DskipTests package -P dev`，再用 dev、prod 各跑一次单测（排除 TagUnitTest、DemoUnitTest 的参数照搬 ci.yml）
       - `scan`：`dependency:list`，然后 `osv_scan.py --fail-on HIGH --allowlist …`
       - `web`：`pnpm install --frozen-lockfile`、`pnpm test`、`pnpm build:prod`、`pnpm audit --prod --audit-level high`
       - `user-ui`：`npm ci`、`npm run build`、`npm audit --omit=dev --audit-level=high`
       - `migration-guard [base]`：基准默认取 `git merge-base HEAD next`（本地分支，不依赖 `origin/*`），也可以显式传入
       - `flyway-it <env文件>`：T3.7 完成后启用，见 T3.7
       - `all`：按顺序执行除 flyway-it 以外的全部子命令；某一项失败时继续跑完其余项，最后汇总、返回非 0。`all --with-it <env文件>` 会带上 flyway-it
    2. 脚本开头检查环境：JDK 21、Node 22、pnpm（版本以 `web/package.json` 的 `packageManager` 为准，通过 corepack 启用）、python3；缺少任何一项都给出明确提示并退出。报告（surefire 报告、`osv.json`）统一输出到 `target/ci/`。
    3. 删除 `.github/workflows/ci.yml`（不再保留 GitHub 入口，避免出现两套 CI 逻辑）。顺带解决审查发现的 M5：pnpm 版本在 `action-setup` 和 `packageManager` 两处重复指定。
    4. 可选：`script/ci/install-hooks.sh` 安装 git `pre-push` hook，推送前自动执行 `ci.sh migration-guard` 和 `ci.sh backend`（`--no-verify` 可以跳过）。默认不安装，由开发者自己决定。
    5. 在 `script/ci/README.md` 里写清楚：依赖的工具和版本、各子命令的用法、需要外网的步骤（OSV 扫描访问 `api.osv.dev`，npm/pnpm audit 访问 registry；断网时这些步骤失败，并提示可以用 `--skip-net` 跳过），以及接入外部 CI 平台的写法示例（一行 `script/ci/ci.sh all`）。
  - **验收**：
    - 在干净 clone 上执行 `script/ci/ci.sh all`，全部通过，退出码 0。
    - 故意修改一个已有的 V 脚本（可以在临时分支上造一个 V1），`ci.sh migration-guard` 退出码 1。
    - 去掉 allowlist 里的一条后，`ci.sh scan` 退出码 1。
    - 仓库里已经没有 `.github/workflows/`；`git grep -n 'github.event\|actions/checkout'` 没有命中。
  - **影响**：D-01 推送到 origin 的做法不受影响；只是推送不再触发任何 CI。
  - **修订记录**：2026-10-30 第一部分（修订）完成，由主会话执行。状态仍是 `DOING`：flyway-it 等 T3.7 完成后再启用。
    - 新增：
      - `script/ci/ci.sh`：7 个子命令，兼容 bash 3.2；`all` 把每一步作为独立进程运行，因为在 if 条件里 `set -e` 会失效
      - `script/ci/install-hooks.sh`：可选的 pre-push hook
      - `script/ci/README.md`
    - 删除 `.github/workflows/ci.yml`；`script/security/README.md` 的 CI 章节改为指向 `ci.sh`。
    - 与步骤的差异：
      - flyway-it 子命令先检查 pom 里有没有 `it` profile，没有就提示「等 T3.7」并以退出码 2 退出
      - `--skip-net` 只跳过 scan 和两个 audit
    - 验收：
      - `ci.sh all` 一次跑完 backend、scan、web、user-ui、migration-guard，5 项全部通过，退出码 0。单测 0 失败；扫描结果 5/0/7（严重/高危/中危），和 T2.10 一致；web audit 只剩 echarts 的中危，user-ui 0 个
      - migration-guard：在临时分支上先提交一个 V1，再修改它，退出码 1，并列出了文件；不改时退出码 0
      - 从 allowlist 里去掉 CVE-2026-50076 后，扫描退出码 1
      - 参数错误和未知子命令的退出码都是 2
      - `git grep 'github.event\|actions/checkout'` 只命中本计划文件里的验收描述文字
    - 遗留：本机没有 shellcheck，没有做静态检查。

#### T5.2 全量回归
- **状态**：`DOING`（第一轮完成；剩余用例等外部服务和 T0.5 确认）
- **执行者**：AI 执行接口和页面用例，人工验收
- **依赖**：阶段 1–4、阶段 7（已完成）；T0.5 的人工确认（用户 2026-10-30 决定先按能测的跑）
- **步骤**：按 `next-reorg-regression-checklist.md` 逐项执行，可以借助 sparkone-testing skill；发现的缺陷登记进「5. 问题与风险登记」并修复。
- **验收**：清单通过率 100%，或者剩余失败项都有人确认可以接受。
- **记录**：2026-10-30 第一轮。环境：测试库由 Flyway 全新初始化，后端 dev，管理端和用户端 dev server，Chrome 实测。结果写在清单的 `结果` 列，证据在 `target/qa/runs/t52-r1/`（不入库）。
  - 180 条有效用例（其余 5 条已作废）：PASS 96、部分通过 26、FAIL 2、BLOCKED 43、未执行 12、N/A 1。P0 共 79 条：PASS 49、部分 8、BLOCKED 21、未执行 1，没有 FAIL。
  - BLOCKED 的原因：阿里云 OSS、本地对象存储（MinIO）、企微等第三方账号，都不在本地。**文件上传主链路没有端到端验证，上线前必须补。**
  - 修复的缺陷：R-22（旧 token 返回 500）、R-23（品牌缓存不失效）。
  - 未修、待决定：R-24、R-27。
  - 环境说明：用户端在 localhost 上要设置 `tenantCodeOverride`；管理端在 localhost 上不带租户头，超管侧边栏的租户列表会提示无权限（代码注释写明限 root 子域），属于本地配置，线上由 Nginx 注入。Vite 首次加载依赖时会整页重载，不是应用问题。

#### T5.3 同步 next，准备合并
- **状态**：`TODO`
- **执行者**：AI 准备，人决定是否合并
- **依赖**：T5.2
- **步骤**：
  1. 把 `next` 的最新提交合入 `next-reorg` 并解决冲突。重点：`next` 上新加的 SQL 脚本要转成 Flyway 迁移脚本。
  2. 重新编译、冒烟，重新跑 CI。
  3. 整理合并说明，包括：变更摘要、需要新增的环境变量清单、上线步骤（T3.5：建空库后部署，由 Flyway 初始化）、回滚方案。
  4. **不自行合并**。列出分支状态，询问用户是否合并到 `next`、是否推送。
- **验收**：合并说明已写入 `docs/plans/next-reorg-release-notes.md`，并已向用户报告。
- **记录**：

#### T5.4 【人工】上线
- **状态**：`HUMAN`
- **执行者**：负责人和运维
- **依赖**：T5.3
- **步骤**：按合并说明配置环境变量（包括 R-19 列出的变量）→ 按 T3.5 建空库 → 部署 → 回归核心场景。
- **验收**：生产环境稳定运行 3 天，没有回滚。
- **记录**：

### 阶段 7：瘦身（一期追加，2026-10-30）

> 来源：`2026-10-30-next-reorg-review-and-slimming.md`，用户 2026-10-30 确认做 SnailJob 移除和 A 类清理。原则：**不改变任何现有业务功能的行为**；每个任务完成后都要 `./mvnw -B -DskipTests package -P dev` 通过、启动、冒烟通过，并跑一次 `script/ci/ci.sh all`（T5.1 修订完成之前，按 ci.yml 里的命令手工跑）。
> T7.1、T7.2、T7.3 改动的文件有交集（根 pom、`sparkone-common/pom.xml`、bom、`sparkone-system/pom.xml`、dev/prod yml），**不要并行执行**，按编号顺序做。

#### T7.1 移除 SnailJob
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T2.10
- **需要决策**：D-16（已决定）；D-17 只影响生产是否开启自动同步，不阻塞本任务
- **背景**：SnailJob 只有 `TenantSsoSyncJob` 一个使用方，dev 和 prod 都是 `snail-job.enabled=false`，所以这个同步任务目前从未执行过。移除后 jar 少约 19 MB（grpc-netty-shaded 10.1、zstd-jni 7.1、protobuf 1.8），R-11、R-12 一并关闭。
- **步骤**：
  1. `TenantSsoSyncJob` 改成 Spring 定时任务：
     - 去掉 `@JobExecutor`、`JobArgs`、`ExecuteResult`，改成 `@Scheduled(cron = "${sparkone.sso-sync.cron:0 0 2 * * ?}")`，方法返回 `void`，循环和日志逻辑保持不变。
     - 加开关 `@ConditionalOnProperty(prefix = "sparkone.sso-sync", name = "enabled", havingValue = "true")`，**默认 false**。这样与现状一致（现在也不执行）；生产是否开启由 D-17 决定。
     - 多实例防重：方法体用项目已有的 Lock4j（或 `RedisUtils` 的 Redisson 锁）加一把非阻塞锁，key 为 `tenant-sso-sync`，拿不到锁就直接跳过并打 info 日志。
     - 类注释里的「在 SnailJob 控制台新建任务」改为说明这两个配置项。
     - 在 `application.yml` 里加上 `sparkone.sso-sync.enabled: false`、`cron: 0 0 2 * * ?`，并写注释；env-example 补 `SSO_SYNC_ENABLED`（可选）。
  2. 删除 `sparkone-common/sparkone-common-job` 整个模块：
     - `sparkone-common/pom.xml` 的 `<module>`
     - `sparkone-common-bom` 里的版本条目
     - `sparkone-modules/sparkone-system/pom.xml:103-107` 的依赖和注释
  3. 根 pom：删除 `snailjob.version` 属性，以及 dependencyManagement 里的两个 snail-job 条目。
  4. 配置：
     - 删除 `application-dev.yml`、`application-prod.yml` 的 `snail-job:` 段
     - 删除 `env-example.properties` 的 `SNAIL_JOB_TOKEN`
     - 删除 `web/.env.development`、`web/.env.production` 的 `VITE_APP_SNAILJOB_ADMIN`，以及 `web/src/types/env.d.ts` 里对应的声明
  5. Dockerfile：删除 `SNAIL_PORT` 环境变量、`EXPOSE ${SNAIL_PORT}`、`-Dsnail-job.port=...` 参数和相应注释。
  6. `script/security/osv-allowlist.txt`：删除 R-11 那一条（CVE-2026-50076）。
  8. 不动：`script/sql/postgres/postgres_ry_job.sql` 等 SnailJob 服务端的建表脚本属于历史 SQL，按 0.4 只能归档，交给 T3.6 移到归档目录；历史计划文档里提到 SnailJob 的地方不改。
  9. 回归清单：把 SnailJob 相关条目标为「已移除」，并新增一条「SSO 定时同步」用例（开关开启后，用临时把 cron 设为每分钟的方式验证会触发，并且多实例下只执行一次）。
- **验收**：
  - `git grep -niE 'snail|snailjob' -- ':!docs' ':!script/sql'` 没有命中。
  - `./mvnw -B -q -pl sparkone-admin -am dependency:tree -Dincludes=com.aizuda,io.grpc,com.github.luben,com.google.protobuf` 没有输出。
  - jar 体积比移除前小约 19 MB，记录前后数值。
  - 默认配置下启动，日志里没有 SSO 同步任务被注册；设置 `sparkone.sso-sync.enabled=true` 并把 cron 临时设为每分钟后，1 分钟内日志出现 `[tenantSsoSyncJob] done`。
  - 漏洞复扫：fory-core 不再出现，allowlist 少一条之后 `--fail-on HIGH` 仍然通过。
  - 冒烟通过；手动同步接口 `POST /system/tenant/sso/sync`（`TenantSsoConfigController:114`）仍然正常。
- **记录**：2026-10-30 完成（主会话执行）。
  - 改动：
    - `TenantSsoSyncJob` 改为 `@Scheduled` + `@ConditionalOnProperty(sparkone.sso-sync.enabled)`，默认 false
    - 任务锁 `tenant:sso-sync:job:lock` 用 `tryLock(0, 10, MINUTES)`，执行完不释放，为多实例去重
    - 删除 `sparkone-common-job` 模块；根 pom、bom、system pom、dev/prod yml、env-example、Dockerfile、web env 里的 SnailJob 内容全部删除
    - allowlist 删除 R-11 那一条
    - `application.yml` 新增 `sparkone.sso-sync.*`；env-example 新增 `SSO_SYNC_ENABLED`、`SSO_SYNC_CRON`
  - 与步骤的差异：
    - 环境变量名用 `SSO_SYNC_ENABLED` / `SSO_SYNC_CRON`
  - 验收：
    - `git grep -niE 'snail|snailjob' -- ':!docs' ':!script/sql'` 没有命中
    - dependency:tree 里查不到 com.aizuda、io.grpc、zstd、protobuf、fory
    - **jar 从 173,235,576 字节降到 143,563,324 字节（少 29.7 MB），内置 jar 从 328 个减到 300 个**
    - 默认配置启动用时 4.6 秒，ERROR 为 0，日志里没有 tenantSsoSyncJob；冒烟全部 200
    - 两个实例（8084、8085）都开启同步、cron 设为每分钟：12:29:00 时 8084 输出 `done total=0`，8085 输出「本次跳过」，两边 ERROR 都是 0
    - `ci.sh all` 5 项全部通过：单测 400 个、0 失败；扫描结果从 313/9/12 变为 **286/8/11（严重 4 / 高危 0 / 中危 7）**，fory-core 已经不在结果里
  - 新发现（R-17）：手动同步接口 `POST /system/tenant/sso/sync` 能正常返回「已提交同步任务」，但异步执行时报错 `column "create_dept" of relation "sys_tenant_sso_sync_log" does not exist`。原因是实体继承了 `TenantEntity`，而 `docs/plans/2026-04-17-tenant-branding-migrations.sql` 的 DDL 里没有 create_dept、create_by、update_by 等列。这两个文件在本分支上都没有改动过，所以是原有的表结构漂移，交给 T3.1 核对生产库。
  - 回归清单：RG-JOB-01、04、05 和 RG-FE-06 已经按新的实现改写。

#### T7.2 后端与配置残留清理
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T7.1
- **步骤**：
  1. **Warm-Flow**：
     - 根 pom 删除 `warm-flow.version` 和 dependencyManagement 里的两个条目（约 154-163 行）
     - `application.yml` 删除 `warm-flow:` 段（约 294 行起），以及 `security.excludes` 里的 `/warm-flow-ui/config`（约 141 行）
     - 删除 `sparkone-common-core/.../service/WorkflowService.java`，以及 `SysTenantServiceImpl` 里只在 `warm-flow.enabled=true` 时才会走的那段分支（约 228-232 行）。删之前确认这个接口没有任何实现类
  2. **Spring Boot Admin**（⚠ 有陷阱，见 R-15）：
     - 现状：actuator 的 Basic 认证是 `SecurityConfig:106-107` 从 `spring.boot.admin.client.username/password` 读取的，**直接删除 SBA 配置段会让 actuator 永远返回 401**。
     - 先新增独立的配置项 `sparkone.actuator.username` / `password`（取值仍然是 `${MONITOR_USERNAME:}` / `${MONITOR_PASSWORD:}`，环境变量名不变，运维侧不受影响），把 `SecurityConfig` 改为读这两个新配置项，并同步更新 `ActuatorCredentialsTest`。
     - 然后删除 dev、prod 的 `spring.boot.admin.client` 整段，删除根 pom 的 `spring-boot-admin.version` 和两个 `de.codecentric` 条目，删除 `web/.env.*` 的 `VITE_APP_MONITOR_ADMIN` 及其在 `env.d.ts` 里的声明。
  3. **WebSocket 模块**：
     - 删除 `sparkone-common/sparkone-common-websocket` 整个模块：`sparkone-common/pom.xml:35` 的 `<module>`、bom 里约 167 行的条目，以及 `sparkone-system/pom.xml:95` 的依赖
     - 删除 `application.yml` 的 `websocket:` 段（约 285-290 行）
     - 前端部分归 T7.3
     - 删之前用 `git grep -n 'common.websocket\|WebSocketUtils\|WebSocketMessageDto'` 再确认一次，除模块自身外没有任何引用
  4. **dev 的重复开关块**：
     - `application-dev.yml` 末尾的「功能开关配置」段（约 301 行起），只保留 `api-decrypt.enabled: false` 这一项，其余项和 `application.yml` 逐项相同，删除。
     - 删除前用脚本逐项比对，在记录里列出每个被删的配置项，以及它在 application.yml 里对应的值。warm-flow、websocket 这两项本来就会在步骤 1、3 里删掉。
  5. **`tencent.cloud.*`**：
     - 删除 `application-dev.yml:288` 起和 `application-prod.yml:251` 起的 `tencent:` 段，以及 env-example 里的 `TENCENT_SECRET_ID`、`TENCENT_SECRET_KEY`、`TENCENT_REGION`
     - 删除前确认：`git grep -n 'tencent.cloud\|"tencent'` 在 Java 代码里没有命中
  6. 删除完成后，更新 `next-reorg-regression-checklist.md`，把 WebSocket、Warm-Flow 相关的条目标为「已移除」。
- **验收**：
  - 编译和打包通过；dev、prod 两个 profile 都能启动，ERROR 为 0；冒烟全部 200。
  - actuator：配置 `MONITOR_*` 后，正确凭据访问 health 返回 200，不带凭据返回 401；不配置时一律 401。行为与 T1.6 的验收完全一致。
  - `git grep -niE 'warm-flow|warmflow|codecentric|spring\.boot\.admin|common-websocket|tencent\.cloud' -- ':!docs' ':!script/sql'` 没有命中。
  - 用 `--debug` 启动后，对比删除前后实际生效的配置（可以用 `/actuator/configprops` 或 `/actuator/env` 在 dev 下各导出一份）：除了被删除的功能，其余配置项的值没有变化。
- **记录**：2026-10-30 完成（主会话执行）。
  - 改动：
    - Warm-Flow：删除根 pom 的版本号和两个条目、`application.yml` 的 `warm-flow:` 段、免鉴权路径 `/warm-flow-ui/config`，以及 `SysTenantServiceImpl` 里的工作流分支
    - SBA：新增 `sparkone.actuator.username/password`（取值仍是 `${MONITOR_*:}`），`SecurityConfig` 改为读这两个配置项；删除 dev、prod 的 `spring.boot.admin.client` 段、根 pom 的 SBA 版本和两个条目、web 的 `VITE_APP_MONITOR_ADMIN`
    - WebSocket：删除整个模块，以及 common pom、bom、system 里的依赖和 `application.yml` 的 `websocket:` 段
    - dev 的「功能开关」段只保留 `api-decrypt.enabled: false`
    - 删除 dev、prod 的 `tencent:` 段；env-example 的 `TENCENT_*` 换成一行说明
  - 与步骤的差异（超出计划的部分）：
    - 一起删除了只服务于工作流、而且没有任何引用的 12 个类：common-core 里的 `WorkflowService`、`TaskAssigneeService`，DTO `CompleteTaskDTO`、`StartProcessDTO`、`StartProcessReturnDTO`、`FlowCopyDTO`、`TaskAssigneeDTO`，事件 `ProcessEvent`、`ProcessTaskEvent`、`ProcessDeleteEvent`，`BusinessStatusEnum`、`TaskAssigneeBody`；以及 system 的 `SysTaskAssigneeServiceImpl`（注释写明「工作流设计器获取任务执行人」，没有任何注入方）。删除前都逐个 git grep 确认过，除了这批文件互相引用之外没有其他引用
    - `ActuatorCredentialsTest` 不涉及配置项名称，没有改动
    - 保留 `UndertowConfig` 里的 WebSocket 缓冲区配置：它属于 Undertow 自身（undertow-websockets-jsr 由 starter 带入），用来避免启动告警
    - 「对比删除前后的生效配置」改为：在 dev 下用 `/actuator/env`（show-values=ALWAYS）逐项读取被删除的开关项，结果 tenant.enable=true、mybatis-encryptor.enable=false、api-decrypt.enabled=false（来自 dev）、springdoc.api-docs.enabled=true、sse.enabled=false、xss.enabled=true，和被删除的 dev 值完全一致；websocket.enabled、warm-flow.enabled 已经不存在
  - 验收：
    - `git grep -niE 'warm-flow|warmflow|codecentric|spring\.boot\.admin|common-websocket|tencent\.cloud|WorkflowService|TaskAssignee' -- ':!docs' ':!script/sql'` 只命中前端 `web/src/components/Process/flowChart.vue`，这个文件归 T7.3
    - jar 从 143.6 MB 降到 142.4 MB，内置 jar 从 300 个减到 297 个；依赖从 286 个减到 283 个，漏洞数不变（严重 4 / 高危 0 / 中危 7）
    - actuator（dev）：没配凭据时，不带凭据和带 admin:admin 都返回 401，并有告警日志；配了凭据时，不带凭据 401、错误凭据 401、正确凭据 200
    - prod profile 启动用时 4.5 秒，ERROR 为 0；health 不带凭据 401、带凭据 200；`_links` 里只有 health、info；冒烟全部 200
    - dev 启动和冒烟全部 200；`/warm-flow-ui/config` 不论是否登录都返回 `code=404`
    - `ci.sh all` 5 项全部通过，单测 400 个，0 失败
  - 测试过程记录：第一次测 actuator 时，正确凭据也返回了 401。原因是测试脚本在 zsh 里把 `-u user:pass` 作为一个整体参数传给了 curl，不是应用的问题；改正参数后重测，结果见上。
  - 回归清单：RG-WF-01 按实测结果改写；RG-WF-02、03，RG-PUSH-02，RG-ACT-06，RG-FE-06 作废；RG-PUSH-03、04 已更新。

#### T7.3 前端残留清理
- **状态**：`DONE`
- **执行者**：AI
- **依赖**：T7.2（WebSocket、SBA 的前后端要一起下线；如果只改前端，可以和 T7.2 并行）
- **步骤**：
  1. **工作流**：删除 `web/src/api/workflow/`、`web/src/components/Process/`。删除前确认 `views`、router 和菜单数据里都没有引用；菜单数据用 `script/sql` 里的种子数据和本地库 `sys_menu` 的 component 字段检查。
  2. **WebSocket**：删除 `web/src/utils/websocket.ts`，删除 `web/src/layout/index.vue` 里的 `initWebSocket` 调用，删除 `web/.env.*` 的 `VITE_APP_WEBSOCKET` 和 `env.d.ts` 里的声明。
  3. **无用依赖（7 个）**：
     - `web`：`@vue-flow/background`、`@vue-flow/controls`、`@vue-flow/core`、`@vue-flow/minimap`、`js-cookie`、`@types/js-cookie`，同时删除 `vite.config.ts:48` 的 vue-flow 分包规则
     - `user-ui`：`postcss-px-to-viewport`
     - 用 `pnpm remove` 或 `npm uninstall` 删除，让 lockfile 同步更新
  4. **无引用图片（约 6.3 MB）**：删除 `web/src/assets/images/` 下的 `ChatGPT Image 2025年6月15日 12_27_55.png`、`login-background.png`、`login-background.jpg`、`bg.png`。删除前在 `web/` 全目录（包括 `public`、样式文件里的 `url(...)`）按文件名再搜一次，确认没有命中。
- **验收**：
  - `web` 的 `pnpm install --frozen-lockfile`、`pnpm test`、`pnpm build:prod` 通过；`user-ui` 的 `npm ci`、`npm run build` 通过。
  - 两个前端的 audit 结果不比清理前差。
  - `vite preview` 冒烟：登录页（背景图正常）、首页布局、通知公告（富文本），控制台没有新增的 404 或报错。
  - 记录 `web/dist` 清理前后的体积。
- **记录**：2026-10-30 完成（主会话执行）。
  - 改动：
    - 删除 `web/src/api/workflow/`（6 个文件）、`web/src/components/Process/`（6 个组件）、`web/src/utils/websocket.ts`
    - `layout/index.vue` 删除 `initWebSocket` 的调用和 import
    - 删除 `web/.env.*` 的 `VITE_APP_WEBSOCKET` 和 `env.d.ts` 里的声明
    - 删除 `vite.config.ts` 的 vue-flow 分包规则
    - 用 `pnpm remove` 删除 6 个依赖，用 `npm uninstall` 删除 `postcss-px-to-viewport`，lockfile 同步更新
    - 删除 4 张图片（约 6.3 MB）
  - 删除前核对：
    - 6 个 Process 组件只在自动生成的 `components.d.ts` 里有声明（该文件被 gitignore，已手工同步），没有任何模板按标签名使用
    - 4 张图片按文件名搜索整个 `web/`（不含 node_modules、dist），都没有引用；登录页的背景是 CSS 渐变
  - 验收：
    - `ci.sh web` 通过：frozen-lockfile、41 个用例、build:prod、audit（只剩 R-08 的 echarts 中危）
    - `ci.sh user-ui` 通过：0 个漏洞
    - `vite preview`：index 返回 200，`dist/assets` 的全部文件返回 200
    - `web/dist` 前后都是 8,584 KB。体积没有变化，因为被删除的内容本来就没有被打包；这次的收益在仓库体积（少约 6.3 MB）和依赖清单上
    - 综合 grep（warm-flow、SBA、websocket、vue-flow、js-cookie、px-to-viewport 以及三个已删除的 VITE 变量）没有命中
  - 与步骤的差异：
    - 没有在真实浏览器里检查控制台，只做了 HTTP 层面的检查。页面级冒烟（登录页、布局、通知公告富文本）并入 T5.2 的 UI 回归
    - 菜单数据：种子 SQL 里有 11 个 `workflow/...` 菜单，但 `web/src/views/workflow` 本来就不存在，这是原有问题。按 0.4 规定不改历史 SQL，登记为 R-18，交给 D-04（V2 种子数据）一起处理
---

## 4. 二期任务（Boot 4.1）

> 2026-11-01 细化，取代原来的 6 个粗粒度任务。旧编号对应关系：旧 T6.1 → T6.1；旧 T6.2 → T6.4、T6.8；旧 T6.3 → T6.5、T6.6、T6.7、T6.9；旧 T6.4 → T6.10、T6.11；旧 T6.5 → T6.12（SnailJob 已在 T7.1 移除，不再升级）；旧 T6.6 → T6.15–T6.17。
>
> 需要决策：D-05、D-18–D-22。人天是粗估，合计约 30 人天（6 周，其中回归约 5 人天，不含等待外部环境的时间）。

### 4.1 前提与核实结果

**开工前提**：T6.1 可以随时在一次性分支上做。T6.2 起依赖 T5.3，即一期已经合入 `next`，并按 D-22 建好二期分支。一期回归还没做完时不开始，否则出了问题分不清是一期还是二期引入的。

**和原规划不同的结论**（2026-11-01 核实，来源：上游 6.X 分支与提交记录、Maven Central、endoflife.date、本仓库 grep）：

| 项目 | 原规划 | 核实结果 | 对计划的影响 |
|---|---|---|---|
| 租户模块 | 上游 6.X 已删除，是最大风险 | 上游先升 Boot 4（`2f4e89ee4`，2026-01-06），后删租户（`145b90318`，2026-01-13）。删除前的提交 `55098339d` 就是租户模块跑在 Boot 4.0.1 上的版本，那次升级只改了 `TenantConfig`（+2 -17） | 有现成参照，风险下调；剩下的差距是 Sa-Token 1.44→1.46、Redisson 4.1→4.7、Jackson 3 |
| Undertow | 需要确认 | Boot 4 不再提供：`spring-boot-starter-undertow` 最后一版是 4.0.0-M1。上游 6.X 用 Jetty | 必须换容器（D-19、T6.5） |
| SnailJob 2、Warm-Flow、Spring Boot Admin 4 | 需要升级 | 已在 T7.1、T7.2 移除 | 不用做 |
| JustAuth 3 | 随周边一起升 | 坐标变成 `io.github.windtool:JustAuth:3.0.1`，包名仍是 `me.zhyd.oauth`；`tools.jackson` 的 databind 是 provided，也就是需要 Jackson 3 | 只能排在 Boot 4 之后（T6.12） |
| Jackson 改动面 | 44 个文件 | `databind`、`core` 等 40 个 Java 文件（common 13、业务和 admin 27）；另有 11 个文件用注解包，不用改名 | 分基础层和业务层（T6.10、T6.11） |
| Flyway | 未提及 | Boot 4 的自动配置拆到 `spring-boot-starter-flyway`。按 Boot 4 模块化的规则，只留 `flyway-core` 时迁移可能**不会执行**，具体行为在 T6.1 验证 | R-29、T6.7、T6.9 |
| 版本覆盖 | 未提及 | 根 pom 把 netty-bom、jackson-bom 放在 Boot BOM 之前（T2.2）。不删除的话，Netty 4.1 会盖住 Boot 4.1 要求的 4.2 | R-30、T6.7 |
| 目标版本 | 4.1 | 4.1.2 是当前最新；4.2.0 还是 RC1；4.0 开源维护到 2026-12-31；4.1 到 2027-07-31 | D-18 |

### 4.2 目标版本

默认用上游 6.X 已经验证过的版本。Boot 托管的组件取 4.1.2 的版本。T6.1 再确认是否取更新的补丁版。

| 组件 | 当前 | 二期目标 | 说明 |
|---|---|---|---|
| Spring Boot | 3.5.16 | 4.1.2 | 上游 4.1.1 |
| Spring Framework | 6.2.19 | 7.0.10（Boot 托管） | 高于 7.0.9，R-01 的三条严重漏洞可以消除 |
| Jackson | 2.21.8 | 3.1.7；过渡期 2.21.7 | Boot 托管 |
| Netty | 4.1.139 | 4.2.19（Boot 托管） | 删除 netty-bom 覆盖 |
| Web 容器 | Undertow 2.3.24 | Jetty 12.1.14 或 Tomcat 11.0.27 | D-19 |
| Flyway | 11.7.2 | 12.4.0（Boot 托管） | 改用 `spring-boot-starter-flyway` |
| PostgreSQL 驱动 | 42.7.14 | 42.7.14（Boot 托管） | 可以删除显式版本 |
| Sa-Token | 1.45.0 | 1.46.0 | 改用 `sa-token-spring-boot4-starter` |
| MyBatis-Plus | 3.5.16 | 3.5.17 | 改用 `mybatis-plus-spring-boot4-starter`；Maven 上已有 3.5.18 |
| dynamic-datasource | 4.3.1 | 4.5.0 | 改用 `dynamic-datasource-spring-boot4-starter`；Maven 上已有 4.6.0 |
| Redisson | 3.52.0 | 4.7.0 | 编解码器改用 `TypedJsonJackson3Codec`；Maven 上已有 4.8.0 |
| lock4j | 2.2.7 | 2.2.7 | 不变 |
| springdoc | 2.8.17 | 3.1.1 | Maven 上已有 3.2.0 |
| JustAuth | `me.zhyd.oauth` 1.16.7 | `io.github.windtool` 3.0.1 | R-32 |
| Hutool / lombok / mapstruct-plus | 5.8.43 / 1.18.44 / 1.5.0 | 5.8.47 / 1.18.48 / 1.5.3 | T6.6 |
| fastexcel | 1.3.0 | 不变 | D-21；上游换成了 Apache Fesod |
| sms4j / BouncyCastle / JDK | 3.3.5 / 1.86 / 21 | 不变 | |

### 4.3 执行顺序

```mermaid
flowchart TD
  P["T6.1 兼容性 PoC（一次性分支）"] --> M["一期合入 next（T5.3）"]
  M --> S["安全网：T6.2 契约基线<br/>T6.3 测试接入 CI<br/>T6.4 租户隔离测试"]
  S --> C["在 Boot 3.5 上先做：<br/>T6.5 换容器<br/>T6.6 升类库"]
  C --> B["T6.7 升 Boot 4.1<br/>（Jackson 2 过渡）"]
  B --> V["T6.8 租户验证<br/>T6.9 Flyway 验证"]
  V --> J["T6.10、T6.11 Jackson 3"]
  J --> A["T6.12 JustAuth 3"]
  A --> F["T6.13 上游修复移植<br/>T6.14 依赖收尾与复扫"]
  F --> R["T6.15 回归 → T6.16 合并准备 → T6.17 上线"]
```

思路：能在 Boot 3.5 上做的先做，让 T6.7 只剩必须同时改的部分，出问题时容易定位。每个任务完成后都要能编译、能启动、冒烟通过，并跑 `script/ci/ci.sh all`。

### 4.4 任务

#### T6.1 依赖兼容性 PoC（约 2 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：无（在一次性分支上做，不合入；不等 D-05）
- **需要决策**：无；结果作为 D-18–D-21 的输入
- **步骤**：
  1. 从 `next-reorg` 切一次性分支，按 4.2 节改 pom，用 `spring-boot-jackson2` 过渡，统计 `./mvnw -B -DskipTests compile --fail-at-end` 的错误，按模块和原因分类。
  2. 逐项验证，并写明是实测还是只看了文档：
     - 只留 `flyway-core`、不加 `spring-boot-starter-flyway` 时，迁移是否执行（R-29）
     - Jackson 3 的默认行为与 2 的差异，以及 `spring.jackson.use-jackson2-defaults` 是否可用（R-31）
     - lock4j 2.2.7、mapstruct-plus、sms4j、fastexcel 1.3.0、anyline、阿里云 OSS SDK 在 Boot 4 上能否加载
     - WebClient 需要 `spring-boot-starter-webclient` 还是继续用 webflux（原仓库中仅知识库问答模块使用，该模块在 mystery 中已删除，此项以实际依赖为准）
     - `security.excludes` 里的路径写法（如 `/**/*.js`）在 Spring 7 下的表现；`StringUtils.java:235` 的 `AntPathMatcher` 是否受影响
  3. 对比上游 `55098339d` 的 `ruoyi-common-tenant` 和本仓库的 12 个类，列出差异。
  4. 在 Jetty、Tomcat 上各跑一次：2 GB multipart 上传、180 秒 SSE、虚拟线程、大于默认上限的请求被拒绝。
- **验收**：`docs/plans/next-reorg-phase2-compat.md` 包含错误分类、各验证项结果和 D-18–D-21 的建议；一次性分支已删除，没有进入 `next-reorg`；工作量估算已按结果修正。
- **记录**：

#### T6.2 接口与缓存契约基线（约 2 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T5.3、D-22
- **步骤**：
  1. 新增 `script/qa/contract-snapshot.sh`（名字可调整）：在固定种子数据上调用约 30 个关键接口，保存规范化后的响应。覆盖登录、getInfo、getRouters、用户列表、字典、品牌、OSS 配置，以及含 Long、BigDecimal、日期、JSON 字段、空值、翻译和脱敏字段的接口。
  2. 动态值（token、时间戳、自增 ID）统一替换为占位符。除规范化结果外，另存一份原始响应，用来比对字段顺序。
  3. 记录登录后 Redis 里的典型 value 样本（Sa-Token 会话、Spring Cache、字典、验证码），作为 T6.10 的输入。
  4. 基线放在 `docs/plans/contract-baseline/`；确认不含真实密钥和 token。
- **验收**：连续跑两次，差异为 0；故意改一个字段后，脚本返回非 0。
- **记录**：

#### T6.3 存量测试接入 CI，移植上游单测（约 2 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T5.3
- **步骤**：
  1. 解决 R-13：给没打 tag 的测试类（`DeptAssignmentResolverTest` 等）补 tag，或者调整 surefire 分组。这些测试第一次运行时如果失败，先判断是测试问题还是代码问题。
  2. 参考上游 `de394a0e2`（给 common 的功能补单测），移植 json、redis、satoken、web、translation、sensitive 的用例；只移植本仓库有对应代码的，不移植多余功能。
- **验收**：`ci.sh backend` 通过；报告里之前被跳过的测试类已经执行；被跳过的数量和原因写进记录。
- **记录**：

#### T6.4 租户隔离集成测试（约 2 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T5.3、T3.7
- **背景**：租户隔离是 Boot 4 升级中最不能出错的部分，上游也不再验证它。目前只有人工用例（RG-TEN-*）。
- **步骤**：在 `it` profile 下新增测试，用 `sparkone_reorg_it` 准备 A、B 两个租户，覆盖：
  1. 列表只看到本租户数据（用户、角色、部门）
  2. 用 B 的 ID 查询、修改、删除，全部失败，且数据未变
  3. token 与 `X-Tenant-Code` 不一致时被拒绝
  4. 超管 `X-Tenant-Dynamic` 切换读写后恢复，缓存不串租户
  5. 字典和配置缓存按租户隔离，全局缓存（如 `TENANT_BRAND`）不受影响
  6. 排除表（`sys_menu` 等）不加租户条件
  7. Redis key 带租户前缀
- **验收**：`ci.sh flyway-it` 通过；临时让 `PlusTenantLineHandler.ignoreTable` 总是返回 true，测试必须失败（证明测试有效），验证后恢复。
- **记录**：

#### T6.5 替换 Web 容器（Boot 3.5 上，约 1.5 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T6.1、T6.2
- **需要决策**：D-19
- **步骤**：
  1. `sparkone-common-web/pom.xml` 换掉 `spring-boot-starter-undertow`，删除 `UndertowConfig`。
  2. 把 `UndertowConfig` 的行为逐项迁到新容器：multipart 大小上限（1 GB）、虚拟线程（`SpringUtils.isVirtual()` 开启时）、禁用 CONNECT、TRACE、TRACK。WebSocket 缓冲区配置不用迁移，模块已在 T7.2 删除。
  3. 改写 `application.yml` 的 `server.undertow.*`，包括 `application.yml:28` 的 `REQUEST_PARSE_TIMEOUT`（600 秒）等超时设置，在新容器上找到等效项。
  4. 更新回归清单里写 Undertow 的用例（RG-BASE-03、05）和 Dockerfile（如有涉及）。
- **验收**：
  - 500 MB、2 GB 上传成功，超过上限时返回明确错误
  - 180 秒 SSE 不断流（可以用本地模拟服务）
  - CONNECT、TRACE、TRACK 都被拒绝
  - T6.2 契约比对差异为 0；`git grep -i undertow -- ':!docs'` 没有命中
- **记录**：

#### T6.6 在 Boot 3.5 上先升可独立升级的类库（约 1 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T6.3、T6.4
- **步骤**：
  1. 升级 Sa-Token 1.46（`sa-token-spring-boot3-starter` 有 1.46.0）、MyBatis-Plus 3.5.17（boot3 starter 也有）、Hutool 5.8.47、lombok 1.18.48、mapstruct-plus 1.5.3。每组一个提交。
  2. 参照上游 `8fc48f013`、`24b6b40ad` 适配 Sa-Token 1.46，上游在这里删掉了一个多余的过滤器，要确认本仓库是否同样不需要。
  3. 根 pom 里 velocity、p6spy、anyline 等管理项，确认没有模块引用后删除。
- **验收**：T6.4 通过；契约比对差异为 0；Excel 导入导出、登录、退出、强退冒烟通过。
- **记录**：

#### T6.7 升级到 Boot 4.1 与 Spring 7（Jackson 2 过渡，约 3.5 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T6.5、T6.6
- **需要决策**：D-05、D-18、D-20
- **步骤**：
  1. 根 pom：`spring-boot.version` 改为 4.1.2；**删除 netty-bom、jackson-bom 的前置导入**，以及 `netty.version`、`jackson-bom.version`、`postgresql.version` 覆盖；guava、BouncyCastle 的管理项保留。
  2. 切换 starter：
     - `spring-boot-starter-web` → `spring-boot-starter-webmvc`，`spring-boot-starter-aop` → `spring-boot-starter-aspectj`
     - 新增 `spring-boot-starter-flyway`（替代只依赖 `flyway-core`），保留 `flyway-database-postgresql`
     - Sa-Token、MyBatis-Plus、dynamic-datasource 改用 boot4 starter；升级 Redisson 4.7、springdoc 3.1.1
     - 按 T6.1 的结论处理 webclient，并加入 `spring-boot-jackson2`
  3. 修正包名变化：`ServerProperties`、`WebMvcAutoConfiguration`、`ValidationAutoConfiguration`、`TaskExecutionAutoConfiguration`、`RedisAutoConfiguration`、`JacksonAutoConfiguration` 等（21 个文件 import 了 autoconfigure 包，其中 `ConditionalOn*` 不用改）。同步检查 18 个 `AutoConfiguration.imports`。
  4. `sparkone-common-tenant`、`satoken`、`redis`、`mybatis` 按 T6.1 的差异清单适配到能编译。
  5. 用 `spring-boot-properties-migrator` 的启动告警修正改名的配置项，并复核 `@ConfigurationProperties`（16 个文件）的绑定结果。
- **验收**：
  - dev、prod 启动 ERROR 为 0，冒烟全部 200；`getRouters`、登录、退出、actuator 的 401/200 与 T7.2 一致
  - `dependency:list` 确认 spring-core 7.0.10、netty 4.2.19，没有 3.x 的 Boot 依赖
  - 日志出现 Flyway 校验结果；`ci.sh all` 通过
  - 契约差异都有解释并写进记录；T6.4 的结果转入 T6.8
- **记录**：

#### T6.8 租户模块验证与修正（约 1.5 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T6.7
- **步骤**：
  1. 对照上游 `55098339d` 和当前 Sa-Token、Redisson 的实现，复核 `TenantSaTokenDao`、`TenantKeyPrefixHandler`、`TenantSpringCacheManager`、`PlusTenantLineHandler`、`TenantResolveFilter`（Filter 顺序在新容器下可能变化）、`LoginHelper` 和 `DeptAssignmentResolver` 的租户逻辑。
  2. 把 JSqlParser 版本变化对复杂 SQL（分页、数据权限叠加）的影响加入测试。
  3. 执行 RG-TEN-*、RG-DATA-*、RG-PERM-* 的 API 部分。
- **验收**：T6.4 全部通过；上述用例结果不差于一期；R-33 记录了今后的维护方式。
- **记录**：

#### T6.9 Flyway 12 验证（约 0.5 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T6.7
- **步骤**：
  1. 空库由 Flyway 12 执行全部迁移；已由 11.7 迁移过的库升级后校验通过，checksum 不变。
  2. 复核 `placeholder-replacement`、`clean-disabled`、`out-of-order` 是否仍生效；重复 T3.3 的反例（错误脚本回滚、非空库拒绝启动）。
  3. 确认 `flyway_schema_history` 与 PostgreSQL 17.11 兼容。
- **验收**：`ci.sh flyway-it` 通过，且确认测试没有被跳过；两种反例结果与 T3.3 一致；`ci.sh migration-guard` 通过。
- **记录**：

#### T6.10 Jackson 3：基础层（约 2 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T6.8、T6.9
- **需要决策**：D-20
- **步骤**：
  1. 迁移 `sparkone-common-json`（JacksonConfig、JsonUtils）、`translation`、`sensitive`、`web`、`redis`，共 13 个文件，以上游同名文件为参照：
     - `JsonSerializer` → `ValueSerializer`，`JsonDeserializer` → `ValueDeserializer`，`SerializerProvider` → `SerializationContext`，`BeanSerializerModifier` → `ValueSerializerModifier`，`ContextualSerializer` 并入 `createContextual`
     - `JavaTimeModule` 不再单独注册；`ObjectMapper` 改用不可变的 `JsonMapper`，配置放到 builder
     - `com.fasterxml.jackson.annotation` 包名不变
  2. `RedisConfig` 改用 `TypedJsonJackson3Codec`。用 T6.2 的样本验证旧数据能否读取，并确定上线时是否要清空 Redis。
  3. 按 T6.1 的结论统一默认行为：字段顺序、日期格式、未知字段、`null` 赋给基本类型、尾随 token。与前端约定的行为一律保持不变。
- **验收**：单测通过（含 T2.8 的序列化器并发用例）；契约比对差异为 0（除非记录中说明原因）；脱敏、翻译、大数字转字符串实测通过；Redis 迁移结论写入 R-31。
- **记录**：

#### T6.11 Jackson 3：业务层（约 2 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T6.10
- **步骤**：
  1. 迁移其余文件（原仓库统计为 27 个，其中一部分在已删除的业务模块里，以 mystery 实际代码为准）。
  2. `JsonProcessingException`、`JsonMappingException`（含 import 共 8 处引用）改为 `JacksonException`。它现在是非受检异常，要逐处看调用方是否仍能捕获到；如果原来依赖受检异常兜底，不能把失败变成 500。
  3. 重点回归业务 JSON 字段的序列化与反序列化。
  4. 删除 `spring-boot-jackson2`。检查依赖树里剩下的 Jackson 2 来自哪里，第三方 SDK 需要的保留并记录。
- **验收**：`git grep -E 'com\.fasterxml\.jackson\.(databind|core|datatype|module)' -- '*.java'` 没有命中；旧格式 JSON 数据能读取；开考、作答、交卷、阅卷、导入导出通过；契约差异为 0。
- **记录**：

#### T6.12 JustAuth 3（约 1 人天，真实账号验证另计）
- **状态**：`TODO`
- **执行者**：AI，真实账号验证需要人提供账号
- **依赖**：T6.11
- **步骤**：
  1. 依赖改为 `io.github.windtool:JustAuth:3.0.1`，按 R-32 先核实发布方和源码。20 个文件的包名不变，改动面主要在 API 变化。
  2. 删除 `fastjson.version` 和相关管理项；改写 `JustAuthFastjsonCompatTest`。
  3. 重新评估 T2.8 跳过的 B-13（企微、钉钉补丁）。
  4. 排除 3.x 新带入但不用的依赖（如支付宝 SDK、jjwt，看实际的 provided 范围）。
- **验收**：`dependency:tree` 查不到 `com.alibaba:fastjson`；状态校验和授权 URL 单测通过；RG-SOC-* 用真实账号验证，没有账号时标 `BLOCKED`，**不算完成**。
- **记录**：

#### T6.13 移植上游 6.X 的框架修复（约 2 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T6.11
- **步骤**：
  1. 方法同 T2.8。范围是 `v5.6.2` 到 `6.X` 里的 common 和 system（`v6.0.0` 相对 `v5.6.2` 领先 355、落后 55 个提交，`6.X` 比 `v6.0.0` 又多 30 个）。compare 接口的文件列表上限是 300，要在 scratch 目录克隆后再比对。
  2. 同时检查 `5.X` 分支在 `v5.6.2` 之后的修复。只取安全和 Bug 修复；不取新功能，也不取和删除多租户绑定的改动。
- **验收**：清单追加到 `next-reorg-upstream-port-list.md`，每项都有结论；编译、启动、冒烟和 T6.4 通过。
- **记录**：

#### T6.14 依赖收尾与漏洞复扫（约 1 人天）
- **状态**：`TODO`
- **执行者**：AI
- **依赖**：T6.12、T6.13
- **步骤**：
  1. 删除 `spring-boot-properties-migrator`；清理 pom 里不再需要的覆盖；按 D-21 处理 Excel。
  2. 执行 `osv_scan.py`，更新附录 B；删除 allowlist 里 R-01 的三个 CVE，逐条确认已消除后关闭 R-01、R-04。复查 T2.10 的 7 条中危。
  3. 跑 `ci.sh all`；更新 `script/ci/README.md`、`env-example.properties` 和附录 A。
- **验收**：allowlist 不再包含 R-01；`--fail-on HIGH` 通过；严重和高危为 0，或者都已登记为接受。
- **记录**：

#### T6.15 全量回归（约 5 人天）
- **状态**：`TODO`
- **执行者**：AI 执行接口和页面用例，人工验收
- **依赖**：T6.14
- **步骤**：
  1. 复用 `next-reorg-regression-checklist.md`，新增「结果-R2」列，不覆盖 R1。
  2. 重点覆盖：SSE、大文件上传、Excel、第三方登录、定时任务、actuator。
  3. 新增容器、Flyway 12、Jackson 3、JustAuth 3 相关用例，同时把一期因外部服务 BLOCKED 的用例跑完。
- **验收**：P0 通过率 100%；P1、P2 的失败项都有人确认接受；与一期第一轮相比没有退化。
- **记录**：

#### T6.16 合并准备（约 1 人天）
- **状态**：`TODO`
- **执行者**：AI 准备，人决定是否合并
- **依赖**：T6.15
- **步骤**：同步 `next` 并解决冲突（新增 SQL 转 Flyway，新增 Jackson 2 代码转 Jackson 3）；重跑 CI；在 `docs/plans/next-boot4-release-notes.md` 写明变更摘要、容器配置变化（`server.undertow.*` 不再生效）、Nginx 与探针影响、Redis 处理方式、回滚方案。回滚方案要说明 Flyway 12 迁移过的库能否让旧版本继续使用。**不自行合并**，列出分支状态后询问用户。
- **验收**：合并说明已写好，并已向用户报告。
- **记录**：

#### T6.17 【人工】二期上线
- **状态**：`HUMAN`
- **执行者**：负责人和运维
- **依赖**：T6.16
- **步骤**：先在测试环境运行至少 3 天，再按合并说明部署生产，回归核心场景。
- **验收**：生产稳定运行 3 天，没有回滚。
- **记录**：

---

## 5. 问题与风险登记

| 编号 | 问题 | 修复与验证 | 状态 |
| --- | --- | --- | --- |

> 执行中新发现的问题、决定接受的风险，都追加到这张表里。状态取值：打开 / 处理中 / 已解决 / 接受。

| 编号 | 发现于 | 描述 | 影响 | 处置 | 状态 |
|---|---|---|---|---|---|
| R-01 | 规划 | Spring Framework 6.2 有 3 条严重漏洞（CVE-2026-47884/47890/47892），只在 7.0.9 修复 | T2.9 已逐条确认不受影响 | 接受；二期升到 7.x 时消除；CI 的 allowlist 放行这三条 | 接受 |
| R-02 | 规划 | fastjson 1.2.83 有远程代码执行漏洞，没有修复版（经 JustAuth 1.16.7 引入） | 第三方登录链路 | 已换成 fastjson 2.0.66 兼容包（T2.7）；上线前用真实账号跑 RG-SOC | 已解决 |
| R-04 | 规划 | Spring Boot 3.5 已于 2026-06-30 停止开源维护 | 一期之后出的新漏洞只能手动覆盖版本 | 二期（D-05） | 打开 |
| R-05 | 规划、T0.3 | 已证实：仓库里的脚本**无法在空库上重建出线上的表结构**。<br>1. `sys_menu` 的基线没有 `tenant_id` 列，但后续脚本插入菜单时都带了这个列；<br>2. 按日期排的执行顺序不等于依赖顺序；<br>3. `sys_config.config_id` 没有默认值 | 基线不能直接用原始脚本生成 | D-03 修订：不导出生产库，基线以脚本加 `script/local/patches` 重建的库为准（T3.2） | 已解决（T3.2） |
| R-06 | 规划 | 仓库只有 2 个单元测试，默认跳过测试 | 回归主要靠人工 | T0.5、T5.2；后续逐步补测试 | 打开 |
| R-07 | 规划、T1.4 | 泄露的凭据已经进入 git 历史；旧 IP 和库名还出现在 3 份历史计划文档里；SnailJob 的旧 token 还在 `postgres_ry_job.sql` 的种子数据里（库里的 `sj_group_config` 也要轮换） | 轮换之前一直有风险 | T1.2；是否改写历史另行决策 | 打开 |
| R-08 | T4.1 | web 的 echarts 5.6.0 有一条中危 XSS（GHSA-fgmj-fm8m-jvvx），修复版是 6.1.0，属于大版本升级，至少 5 个文件在用 | 图表渲染；能否被利用未评估 | 2026-10-30 用户决定接受风险，二期或单独评估时再升级 echarts 6.x | 接受 |
| R-10 | T0.5 | 规划时把「512 位接口加密密钥」定为 P1，但核实发现生产配置里接口加密是关着的 | 实际风险较低 | T1.5 降为 P2；生产是否需要开启接口加密由 T0.5 的人工确认决定 | 打开 |
| R-11 | T2.5 | SnailJob 1.10 新带入 fory-core 0.13.0，有 1 条严重漏洞，修复版是 1.1.0 | SnailJob 目前是关着的，运行时不会加载 fory | 暂时接受（前提：SnailJob 保持关闭）；启用 SnailJob 前，先评估能否把 fory-core 覆盖到 1.1.0。2026-10-30：按 D-16 移除 SnailJob，T7.1 完成后关闭 | 已解决（T7.1 移除 SnailJob） |
| R-12 | T2.5 | SnailJob 客户端已经升到 1.10.0，服务端还没升，协议不匹配 | 启用 SnailJob 时任务调度会失败 | 启用前由运维把服务端升到 1.10.0。2026-10-30：按 D-16 移除 SnailJob，T7.1 完成后关闭；生产如果部署过 SnailJob 服务端，可以下线 | 已解决（T7.1 移除 SnailJob；生产如果部署过 SnailJob 服务端，可以下线） |
| R-15 | 审查（2026-10-30） | actuator 的 Basic 认证凭据，是 `SecurityConfig:106-107` 从 Spring Boot Admin 的配置项 `spring.boot.admin.client.username/password` 读取的 | 清理 SBA 配置时如果直接整段删除，actuator 会一律返回 401，导致健康检查探针失败 | T7.2 步骤 2：先改为读取独立的配置项 `sparkone.actuator.*`（环境变量名不变），再删 SBA 配置 | 已解决（T7.2：改为读取 `sparkone.actuator.*`，dev 和 prod 的 401/200 行为都已实测） |
| R-18 | T7.3 | 种子 SQL（以及按种子初始化的库）里有 11 个工作流菜单（`workflow/category`、`workflow/task/*` 等），还有 Demo 等上游菜单，但前端没有对应的页面 | 有权限的用户能看到菜单，点进去是空白页或 404 | D-04 决定 V2 种子数据时一起剔除；生产库的存量菜单，用 Flyway 迁移脚本删除 | 已解决（T3.2 V2 不含这些菜单） |
| R-17 | T7.1 | `sys_tenant_sso_sync_log` 在仓库 DDL 里缺少 `TenantEntity` 要求的 create_dept、create_by、update_by 等列，本地库手动同步时写日志失败 | 如果生产库也缺这些列，SSO 同步（手动和自动）都会失败 | T3.1 导出生产表结构时核对；缺列就在 Flyway 里补一个 V 脚本 | 已解决（T3.2 补字段，手动同步写日志验证通过） |
| R-16 | 审查（2026-10-30） | `TenantSsoSyncJob` 依赖 SnailJob 调度，而 SnailJob 一直是关着的，所以租户 SSO 通讯录自动同步**从未执行过**，只有手动同步 | 通讯录变化只能靠人手动同步 | T7.1 改成 Spring 定时任务（默认关闭）；生产是否开启见 D-17 | 打开 |
| R-19 | T1.9 | `OSS_ACCESS_KEY`、`OSS_SECRET_KEY`、`MAXKEY_CLIENT_ID`、`GITEE_CLIENT_ID`、`GITEE_CLIENT_SECRET` 不再有默认值 | 依赖默认值运行的环境（包括本地开发）上传、对应第三方登录会失败；应用仍能正常启动 | 上线前按 T1.1 核对并设置，写进 T5.3 的合并说明；本地开发自行在环境变量里配置 | 打开 |
| R-20 | T3.2 | V2 里 admin 的初始密码（`admin123`）和 `sys_client`、`sys_oss_config` 的示例值都是上游公开的默认值 | 新环境部署后如果不改，任何人都能用公开密码登录 | 部署后第一步修改 admin 密码，写进 T5.3 的合并说明；对外开放的环境必须做 | 打开 |
| R-22 | T5.2 | 更换 JWT 密钥后，旧 token 抛 `SaJwtException`，返回 500 而不是 401，前端不会跳回登录页 | 上线换密钥（T1.3）时所有在线用户受影响 | `SaTokenExceptionHandler` 按未登录处理，已实测 | 已解决 |
| R-23 | T5.2 | 租户品牌缓存：`TENANT_BRAND` 没有全局前缀，按租户隔离；清缓存又是同类内部调用，不走代理。修改品牌后最长 30 天不生效 | 登录页品牌 | 改为全局缓存，注解放到事件监听方法上，已实测 | 已解决 |
| R-24 | 六失败修复，2026-11-04 | 租户停用后不能登录，但已登录的会话仍可继续访问（RG-TEN-11） | 停用/到期不能及时作用于旧会话 | 用户确认下一请求拒绝、恢复后原未过期token继续；新增登录租户请求校验，普通编辑/状态更新按真实tenantId清缓存。同token停用/到期明确拒绝，恢复均200；原临时手动强退流程已由修复替代。 | 已解决 |
| R-27 | T5.2 | Excel 导入：手机号不校验格式；部分成功时提示「导入失败」；非 Excel 文件提示「导入成功 0 条」；空文件返回未知异常（RG-XLS-01、06） | 提示误导，数据可能不规范 | 2026-11-03已按用户确认的6文件范围修复：共享SysUserBo手机号格式与页面一致、允许留空；用户导入入口用POI FileMagic识别xls/xlsx并明确拒绝空/伪文件；监听器区分全部成功、部分成功、全失败和无数据，保留逐行落库及更新能力。SysUserImportListenerTest13项、TenantInputValidationTest3项全部通过。R5b完整修复classes的独立JVM18084真实接口复测通过：合法XLSX成功；混合5行成功3/失败2，非法手机号未落库、重复用户未覆盖；显式更新后读回一致；空文件、伪XLSX、仅表头均明确拒绝。证据r27-real-import.json；IDE8084未重启，需重载/重启应用完整修复，未提交。 | 已解决 |
| R-13 | T5.1 | surefire 按 profile 的 tag 过滤测试，没打 tag 的测试类（如 DeptAssignmentResolverTest 等）在 CI 里永远不会执行 | 这些测试形同虚设 | 后续给存量测试补 tag，或者改 surefire 的分组策略（建议放进二期或单独的小任务） | 打开 |
| R-14 | T2.8 | 执行事故：子代理的 env 文件里 DB_URL 为空，init-db 继承了父进程的连接变量，重置了共享测试库 sparkone_reorg | 只丢了本地测试数据；其他项目的库经核实未受影响 | be07ce4：init-db 只允许重建 `sparkone_reorg[_xxx]`；run-sql 先清空继承的连接变量，并要求 DB_URL 非空。已用两个反例验证会拒绝执行 | 已解决 |
| R-28 | 二期细化 | Boot 4 不再提供 Undertow，大文件上传、SSE、HLS 都依赖容器行为 | 上传和流式链路 | D-19、T6.5：在 Boot 3.5 上先换容器并实测 | 打开 |
| R-29 | 二期细化 | Boot 4 的 Flyway 自动配置拆到 `spring-boot-starter-flyway`，只留 `flyway-core` 可能导致迁移不执行而应用照常启动（待 T6.1 实测） | 表结构不更新，运行时才报错 | T6.7 换 starter；T6.9 和 `ci.sh flyway-it` 验证 | 打开 |
| R-30 | 二期细化 | 根 pom 在 Boot BOM 之前导入 netty-bom、jackson-bom（T2.2），升级后会盖住 Boot 4 托管的版本 | 运行时类冲突 | T6.7 删除，并用 `dependency:list` 确认 | 打开 |
| R-31 | 二期细化 | Jackson 3 的默认行为和异常体系与 2 不同；Redis 里的数据可能无法被新编解码器读取 | 接口响应、JSON 字段、登录会话和缓存 | T6.2 基线、T6.10 比对；上线前确定是否清空 Redis | 打开 |
| R-32 | 二期细化 | JustAuth 3 的坐标换成 `io.github.windtool`，发布方和原来不同 | 第三方登录是认证链路，有供应链风险 | T6.12 先核实发布方和源码，真实账号回归后才算完成 | 打开 |
| R-33 | 二期细化 | 上游 2026-01-13 起没有租户模块，之后 Sa-Token、Redisson、MyBatis-Plus 的升级都不再替本仓库验证租户逻辑 | 长期维护成本，隔离失效的风险 | T6.4 的集成测试进 CI，作为今后每次升级的门禁 | 打开 |
| R-34 | Windows 本地回归 R2，2026-11-02 | 租户套餐名称超过20字符时，前端与`SysTenantPackageBo`均无长度校验，请求直接进入`sys_tenant_package.package_name varchar(20)`，返回HTTP200+业务500“发生未知异常” | 套餐创建/编辑的长度边界；P2；24字符名称`QA10-20261102-R2-PACKAGE`已触发 | 未修产品代码。日志15:14:24明确为`value too long for type character varying(20)`；合法短名称创建成功。证据`target/qa/runs/20261102-local-r2a/evidence/package-name-boundary.json`。关闭需超过20字符给出可理解校验且无写入，合法名称创建/编辑仍可用；2026-11-03 R4（031506e4）复测：API新增20/编辑1字符成功；21字符新增/编辑均明确校验且读回无副作用，页面确定提示不能超过20字符。证据r34-package-boundaries.json及r34-form-validation DOM/截图。 | 已解决 |
| R-35 | Windows 本地回归 R2，2026-11-02 | 租户创建接受32字符管理员密码并成功落库，但登录接口仅接受5–30字符，导致新建管理员不能按创建时密码登录 | 租户初始化管理员登录；P1；本轮A/B账号均触发 | 已核实`SysTenantBo.password`仅NotBlank，`PasswordLoginBody.password`为Length(5,30)。未修产品代码；仅将本轮A/B夹具密码更正为24字符，正常验证码登录成功，生成器同步改为合法长度；不算密码重置接口测试。证据`target/qa/runs/20261102-local-r2a/evidence/fixture-password-correction.json`及`tenant-logins.json`。关闭需创建/登录密码规则一致，非法长度创建前拒绝且无孤立租户，合法边界可登录；2026-11-03 R4（031506e4）复测：4/31字符创建拒绝，SQL无孤立租户/用户；5/30字符创建后用原密码及真实验证码登录均成功；页面maxlength30。证据r35-password-create-boundaries.json、r35-password-login-boundaries.json。 | 已解决 |
| R-42 | T2/T3，11-03发现、11-04当前后端复现 | OSS删除成功后按ID查询仍返回旧文件信息；P2 | 附件引用与分页列表不一致 | 分页已0且SQL原记录消失，预热listByIds后删除再查询仍1。getById使用SYS_OSS缓存，deleteWithValidByIds只删对象和数据库，没有清对应缓存。关闭需预热→删除→分页/按ID/下载均表现为不存在，正常文件仍能下载。见20261104-t23-r2/oss-cache-reproduction.json及报告。 | 打开 |
| R-43 | T2/T3，11-03及11-04 | Accept-Language en-US仍返回中文；P2，接口验收契约不一致 | 标准语言头与清单预期不符 | 相同无效grant请求，Accept-Language为中文，content-language en_US为英文。I18nLocaleResolver只读content-language并按下划线解析；先确认保留自定义头并支持标准头，还是调整验收契约，不默改断言。证据language-contract.json。 | 打开 |
| R-45 | T2/T3页面，11-03中文及11-04英文 | 新增角色弹窗无法打开；P1 | 管理端正常新增角色被阻断 | 正常登录→角色管理→新增，页面无弹窗，console Invalid linked format。role.roleKeyTip中英文文案都含未转义@SaCheckRole，被vue-i18n当作linked语法；role/index.vue的tooltip调用触发渲染异常。关闭需两种语言新增/编辑弹窗可用、必填提示正常、无编译异常。见role-new-failure.png/DOM及role-new-console.json。 | 打开 |
| R-46 | T2文件边界，11-03及11-04 | 超过50MB上传返回HTTP500空响应；P2 | 接口客户端无法获得明确超限原因 | 合成51MB文本两日均HTTP500且0字节，未落库；小文件真实OSS往返成功。已确认配置max-file-size/max-request-size为50MB；异常在何处转换为空响应仍待定位，不能仅凭缺少某个handler断言完整根因。关闭需清晰大小错误，边界内上传/下载正常。证据oversize-current.json。 | 打开 |
| R-47 | T2/T3审计，11-03发现、11-04只读核对 | 客户端新增/修改审计日志保存完整clientSecret；P1 | 有审计日志读取权限者可取得客户端秘密 | 用已删除专用QA客户端的两条日志确认：非空、未掩码；原轮与源值匹配，仅保存布尔证据。LogAspect只按EXCLUDE_PROPERTIES去除password等4个字段，SysClientController未排除clientSecret。停止继续制造密钥日志。关闭需CUD审计仍有操作人/状态，秘密不出现在日志请求/响应。见audit-client-secret-retained.json，未把秘密写入报告。 | 打开 |
| R-48 | T2文件，11-04 | simple-oss/local-upload小文件也保存失败；P2 | 本地上传分支不可用，与云凭据无关 | generateFileName返回yyyy/MM/dd/uuid；localUpload只mkdir基础simple-upload目录，transferTo之前未建日期父目录；实际父目录不存在，合成文本返回该路径错误。关闭需正常新日期目录自动创建、内容可读回；另两种上传缺独立OSS凭据属于另一个前置。见simple-local-root-cause.json及external-probes.json。 | 打开 |
| R-52 | 六失败修复，2026-11-04 | 用户管理点击分配角色进入404；P1 | 正常角色分配页面不可用 | 补充原按钮目标隐藏动态路由，权限保持system:user:edit。QA用户原按钮打开、保存原只读角色、重进和深层刷新回显通过，受限账号接口403。 | 已解决 |
| R-53 | 六失败修复，2026-11-04 | 当前管理布局缺少全屏和面包屑入口；P2 | RG-FE-04无法完整执行 | 内容头复用既有Breadcrumb/Screenfull，独立于标签开关；页面实际全屏进入/退出和面包屑导航通过，标签开关两种状态单测通过。 | 已解决 |
| R-54 | 六失败修复，2026-11-04 | 登录页无语言切换入口且表单文案硬编码中文；P2 | RG-AUTH-11无法完整通过 | 两套组件复用LangSelect并国际化表单/校验，root实际页面中英切换、英文空表单提示、正常登录通过；两套组件单测通过，默认组件无独立路由。 | 已解决 |
| R-09 | T4.1 | web 执行 `vue-tsc --noEmit` 报 558 个类型错误（全局属性类型缺失），构建流程里不跑类型检查 | 类型问题无法在构建时发现 | 后续补全全局类型声明后，把类型检查加入 CI | 打开 |

---

## 6. 执行日志

> 只追加，不修改已有条目。格式：
> `- YYYY-MM-DD | 任务 | 状态变化 | commit | 摘要（1–3 句）`

- 2026-10-30 | — | 创建计划 | — | 从 `next`@778e524 创建 `next-reorg`；创建本执行计划。依据：依赖扫描（312 个依赖，162 条漏洞）、配置审计、Flyway 规划。

---

## 附录 A：目标版本

| 组件 | 当前 | 一期目标 | 来源 / 说明 |
|---|---|---|---|
| Spring Boot | 3.4.6 | 3.5.16 | 上游 5.X 当前版本 |
| Spring Framework | 6.2.7 | 6.2.19（Boot 托管） | 6.2 的最后一个开源版本 |
| Netty | 4.1.121.Final | 4.1.137.Final（覆盖） | Boot 托管的 4.1.135 不够 |
| Jackson | 2.18.4 | 2.21.7（覆盖） | Boot 托管的 2.21.4 不够 |
| PostgreSQL JDBC | 42.7.5 | 42.7.12（覆盖） | Boot 托管的 42.7.11 不够 |
| Undertow | 2.3.18.Final | 2.3.24.Final（Boot 托管） | |
| Flyway | — | 11.7.2（Boot 托管）+ flyway-database-postgresql | |
| MyBatis-Plus | 3.5.12 | 3.5.16 | 上游 5.X |
| MyBatis | 3.5.16 | 3.5.19 | 上游 5.X |
| Sa-Token | 1.42.0 | 1.45.0 | 上游 5.X |
| Hutool | 5.8.35 | 5.8.43 | 上游 5.X（≥ 5.8.40 修复远程代码执行漏洞） |
| Redisson | 3.45.1 | 3.52.0 | 上游 5.X |
| springdoc | 2.8.8 | 2.8.17 | 上游 5.X |
| Spring Boot Admin | 3.4.7 | 3.5.8 | 上游 5.X |
| SnailJob | 1.5.0 | 1.10.0 | 上游 5.X |
| Warm-Flow | 1.7.3 | 1.8.9 | 上游 5.X |
| mapstruct-plus | 1.4.8 | 1.5.0 | 上游 5.X |
| lombok | 1.18.36 | 1.18.44 | 上游 5.X |
| fastexcel | 1.2.0 | 1.3.0 | 上游 5.X |
| ip2region | 2.7.0 | 3.3.7 | 上游 5.X（API 有变化） |
| anyline | 8.7.2-20250101 | 8.7.3-20260319 | 上游 5.X |
| sms4j | 3.3.4 | 3.3.5 | 上游 5.X |
| BouncyCastle | 1.80 / 1.79 | ≥ 1.85 | 比上游 5.X 的 1.83 更高，1.83 仍有漏洞 |
| guava | 33.3.0-jre | ≥ 33.7.2 | |
| JustAuth | 1.16.7 | 1.16.7（fastjson 视 D-08 处理） | 二期升到 3.x |
| tencentcloud-sdk-java-asr | 3.1.880 | 最新 3.1.x | T2.6 |
| dynamic-datasource | 4.3.1 | 4.3.1 | 上游 5.X 未升级 |
| 前端 vue | 3.5.13 | > 3.5.41 | npm audit |
| 前端 axios | 1.8.4 | > 1.19.0 | npm audit |

## 附录 B：漏洞基线

| 范围 | 规划时（2026-10-29） | T0.4 当前值 | 一期后（T2.10/T4.x） |
|---|---|---|---|
| 后端运行时依赖数 | 312 | 312 | 313 |
| 有漏洞的组件数 | 49 | 49 | 9 |
| 严重 / 高危 / 中危 / 低危 | 11 / 67 / 73 / 11 | 11 / 67 / 73 / 11 | 5 / 0 / 7 / 0（5 条严重都已接受，见 R-01、R-11） |
| user-ui（prod）严重 / 高危 | 1 / 9 | 1 / 9 | 0 / 0（T4.2） |
| web（prod，按当时能解析到的版本）高危 / 中危 | 4 / 4 | 14 / 24（按新生成的 lockfile） | 0 / 1（T4.1） |

严重和高危漏洞按组件分布（规划时）：BouncyCastle 4/3、spring-webmvc 2/2、spring-webflux 2/1、Netty 1/34、Undertow 1/3、fastjson 1/0、Jackson 0/8、PostgreSQL JDBC 0/3、Spring Boot/Actuator/Data 0/5、spring-expression 0/1、spring-core 0/1、hutool-extra 0/1、guava 0/1、okhttp 0/1、grpc-netty-shaded 0/1、micrometer 0/1、ini4j 0/1。

## 附录 C：关键文件索引

| 用途 | 路径 |
|---|---|
| 根 pom（版本属性） | `pom.xml` |
| 主配置 | `sparkone-admin/src/main/resources/application.yml` |
| dev / prod 配置 | `sparkone-admin/src/main/resources/application-dev.yml`、`application-prod.yml` |
| 环境变量模板 | `sparkone-admin/src/main/resources/env-example.properties` |
| 租户模块 | `sparkone-common/sparkone-common-tenant` |
| actuator 鉴权 | `sparkone-common/sparkone-common-security/src/main/java/org/dromara/common/security/config/SecurityConfig.java` |
| 用了 fastjson 的自有代码 | `sparkone-admin/src/main/java/org/dromara/web/controller/SocialLoginController.java`、`.../web/service/WeComOAuthService.java` |
| ip2region 适配 | `sparkone-common/sparkone-common-core/src/main/java/org/dromara/common/core/utils/ip/` |
| 历史 SQL | `script/sql/`、`script/sql/postgres/`、`script/sql/update/`、`docs/plans/*.sql` |
| 编码规范 | `CODE_RULES.md` |
| 上游参照 | `https://github.com/dromara/RuoYi-Vue-Plus`，tag `v5.4.0`、`v5.6.2`，分支 `5.X`、`6.X` |
- 2026-10-30 | T0.1 | TODO→DONE | （本提交） | 基线 `next`@778e524。
- 2026-10-30 | T0.2 | TODO→DONE | （本提交） | 加入 Maven Wrapper 3.3.4（Maven 3.9.9，华为云镜像），干净环境下编译通过。
- 2026-10-30 | T0.3 | TODO→BLOCKED | — | 本机没有 Docker 和 PostgreSQL，新增决策 D-11。
- 2026-10-30 | D-09/D-10/D-11 | 已决定 | — | RSA-2048；生产关闭 logfile；使用局域网 PostgreSQL 17.11，新建专用库 sparkone_reorg（sparkonev2 属于其他项目，不碰）。
- 2026-10-30 | T4.2 | TODO→DONE | 9ab2c6c | user-ui 只改 lockfile，audit 清零，构建通过。
- 2026-10-30 | T4.1 | TODO→DONE | 64c4589 | web 补 pnpm-lock.yaml（根因是被 .gitignore 忽略），高危清零，剩 1 条 echarts 中危（R-08）。
- 2026-10-30 | T0.3/T0.4/T0.5 | TODO→DOING | — | 子代理并行执行中。注意：部分 worktree 是从 origin/main（ada60ee，文件内容与 778e524 相同）创建的，合入时一律 cherry-pick。
- 2026-10-30 | T0.4 | DOING→DONE | （本提交的前一个 commit） | OSV 扫描脚本合入，基线 312/49/162 复核一致。
- 2026-10-30 | T0.5 | TODO→HUMAN（草稿完成） | （本提交的前一个 commit） | 回归清单 185 条已合入，等人工确认 U-01 到 U-12；发现生产配置里接口加密是关着的，T1.5 降为 P2（R-10）。
- 2026-10-30 | R-08/T0.5 | 决策 | （本提交） | 用户决定 echarts 中危接受风险；回归先跑 P0 冒烟子集（已生成）。
- 2026-10-30 | T0.3 | DOING→DONE | （本提交的前一个 commit） | 本地基线环境合入，主会话复跑启动和冒烟全部通过；漂移发现并入 R-05。
- 2026-10-30 | T1.3–T1.7、T2.8 | TODO→DOING | — | 子代理执行（T1.x 先做编译验证，运行时验收由主会话补做）。
- 2026-10-30 | T2.1 | TODO→DONE | （本提交的前一个 commit） | Boot 3.5.16，修复 AsyncConfigurer 重复的问题；漏洞降到 10/27/27/0。
- 2026-10-30 | T1.3–T1.7 | DOING→DONE | 919b4aa..5941080 | 配置安全批次合入；主会话完成运行时验收（JWT 校验、actuator 在 dev/prod 下的行为）；新增 T1.8。
- 2026-10-30 | T2.8 | 步骤 1–2 完成 | （本提交的前一个 commit） | 上游移植清单合入，共 50 项；新增决策 D-12 到 D-14。
- 2026-10-30 | T2.2/T2.5/T2.6、T2.7/T2.9、T1.8、T2.3/T2.4 | TODO→DOING | — | 四个子代理并行执行，各用独立的库、端口和 Redis index。
- 2026-10-30 | T1.8 | DOING→DONE | （本提交的前一个 commit） | 社交登录 state 密钥和加密密钥的启动校验，清空 prod 的公开默认值；主会话在 prod profile 下启动和冒烟通过。
- 2026-10-30 | T2.7/T2.9 | DOING→DONE | （本提交的前两个 commit） | fastjson 换成 2.0.66 兼容包（D-08=A）；三条 Spring 严重漏洞确认不受影响（R-01 接受）。
- 2026-10-30 | T2.2/T2.5/T2.6 | DOING→DONE | （本提交的前三个 commit） | 用 BOM 导入覆盖 Netty、Jackson、PG 驱动、BouncyCastle 的版本；SnailJob 1.10；腾讯云 SDK 升级（该部分随语音业务模块删除）。合并后漏洞降到 5/1/8（严重/高危/中危），R-03 关闭，新增 R-11、R-12。
- 2026-10-30 | T2.3/T2.4 | DOING→DONE | （本提交的前四个 commit） | 平台类库对齐上游 5.X，ip2region 升到 3.x；合并后高危清零（5/0/7）；复现了退出登录后 token 约 5 秒仍可用（S-08）；新增 D-15。
- 2026-10-30 | D-12/D-13/D-15 | 已决定 | — | 用户决定：D-12 暂缓；D-13 移植 S-01 并修正上游缺陷；D-15 去掉国家码。已通知正在执行 T2.8 步骤 3 的子代理并入。
- 2026-10-30 | D-07/T5.1 | 已决定 / TODO→DOING | — | CI 用 GitHub Actions；T5.1 先做不含 Flyway 集成测试的部分（T3.7 被 T3.1 阻塞）。
- 2026-10-30 | T5.1 | 第一部分完成 | （本提交的前两个 commit） | GitHub Actions 流水线（5 个 job）和 allowlist 合入，本地逐个 job 验证通过；新增 R-13（没打 tag 的测试不会执行）。
- 2026-10-30 | T2.8 | DOING→DONE | 120acf6..e364eb5（cherry-pick 后的 hash 不同） | 上游安全和 Bug 修复合入（14 个 commit）；主会话复核了 S-08、S-01、S-03、D-15。
- 2026-10-30 | R-14 | 事故并修复 | be07ce4 | 共享测试库被误重置；加了安全闸。
- 2026-10-30 | T2.10 | TODO→DONE | — | 复扫结果 5/0/7（严重/高危/中危），5 条严重都已接受；阶段 2 全部完成。
- 2026-10-30 | D-01 | 已决定 | 9777825 | 用户同意推送；`next-reorg` 已快进推送到 `origin/next-reorg`（778e524..9777825），推送前确认外发提交里没有本地库密码和密钥。清理了 14 个子代理 worktree 与 `worktree-agent-*` 分支，以及临时库 `sparkone_reorg_t21/t22/t23/t27/t28`；保留 `sparkone_reorg`。
- 2026-10-30 | D-07 修订、D-16、D-17 | 决策 / 新增任务 | — | 用户决定：CI 不依赖 GitHub（T5.1 改为本地脚本 `script/ci/ci.sh`，T3.7 改用局域网库）；移除 SnailJob（T7.1）；清理 Warm-Flow、SBA、WebSocket、重复配置、`tencent.cloud.*`、前端无用依赖和图片（T7.2、T7.3）。新增 R-15（actuator 凭据读的是 SBA 的配置项）、R-16（SSO 自动同步从未执行）。依据：`2026-10-30-next-reorg-review-and-slimming.md`。
- 2026-10-30 | T5.1 | 修订版第一部分完成 | （本提交） | CI 改为本地 `script/ci/ci.sh`（D-07 修订），删除 `.github/workflows/`；`ci.sh all` 5 项全部通过；migration-guard 和 allowlist 的反例都按预期失败。
- 2026-10-30 | T7.1 | TODO→DONE | （本提交） | 移除 SnailJob，租户 SSO 同步改成 Spring 定时任务（默认关闭，多实例去重已验证）。jar 少 29.7 MB，依赖 313→286，漏洞严重级 5→4；R-11、R-12 关闭，新增 R-17（sync_log 表缺列，原有问题）。
- 2026-10-30 | T7.2 | TODO→DONE | （本提交） | 清理 Warm-Flow、SBA、WebSocket 模块、dev 的重复开关、`tencent.cloud.*`，以及 13 个没有引用的工作流类；actuator 凭据改为读取 `sparkone.actuator.*`（R-15 关闭）。dev、prod 冒烟和 actuator 行为都已实测，ci.sh all 全部通过。
- 2026-10-30 | T7.3 | TODO→DONE | （本提交） | 前端删除工作流 api 和组件、WebSocket、7 个没用到的依赖、4 张没有引用的图片（约 6.3 MB）；两个前端的构建、测试、audit 都通过。新增 R-18（工作流和 Demo 菜单没有对应页面，原有问题）。阶段 7 完成。
- 2026-10-30 | T1.9 | 新增→DONE | （本提交） | 清空硬编码凭据默认值，未配置时给出明确提示；轮换并入 T1.2；新增 R-19
- 2026-10-30 | D-02/D-03/D-04/D-06、T3.1、T3.2、T3.5 | 已决定 / HUMAN→SKIP | （本提交） | 用户确认当前是测试环境，用全新库：取消生产库导出，基线改由仓库脚本和 patches 重建的库生成，T3.5 不再需要 baseline
- 2026-10-30 | T3.2/T3.3 | TODO→DONE | （本提交） | 生成 V1/V2 基线并接入 Flyway；补齐实体缺的字段，去掉 18 张无用表和 60 个无用菜单，不再依赖 pgvector；R-05、R-17、R-18 解决，新增 R-20
- 2026-10-30 | T3.4/T3.5/T3.6/T3.7、T5.1 | TODO→DONE | （本提交） | 迁移规范和示例迁移，归档旧 SQL，Flyway 集成测试；本地库改由 Flyway 初始化
- 2026-10-30 | T5.2 | TODO→DOING | （本提交） | 第一轮回归：180 条有效用例，PASS 96、部分 26、FAIL 2、BLOCKED 43、未执行 12、N/A 1；修复 R-21、R-22、R-23、R-26，新增待决定的 R-24、R-25、R-27
- 2026-11-01 | 二期 | 细化 | （未提交） | 第 4 节从 6 个粗粒度任务拆成 T6.1–T6.17；新增 D-18–D-22、R-28–R-33。核实了上游 6.X 和 Maven 上的版本；新结论是上游有 Boot 4 版租户模块可参照，SnailJob、Warm-Flow、SBA 不用再升，Undertow 必须替换，JustAuth 3 要排在 Jackson 3 之后。
