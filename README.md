# 神秘访客管理系统（mystery）

神秘访客管理系统的基础框架。**目前只含框架**：多租户、系统管理、租户管理、系统监控、登录（账号密码、企业微信、第三方社交登录、小程序登录）和企业微信通讯录同步。神秘访客的业务模块尚未建立，后续在此基础上开发。

当前版本：1.0.0（见 `CHANGELOG.md`）。

## 来源与许可

- 从 SparkOne 培训考试仓库的分支 `next-wsy`（提交 `9249c0b1`，2026-12-01）抽取而来，物理删除了考试、学习、知识库问答、语音业务四个模块，不带 git 历史。
- SparkOne 基于开源项目 [RuoYi-Vue-Plus](https://github.com/dromara/RuoYi-Vue-Plus) 5.4.0 二次开发，遵循 MIT 许可，原始版权声明保留在 `LICENSE`。
- 与 SparkOne 已彻底分家，不再合并原仓库的改动；以后需要原仓库的框架修复时手工参照。
- 模块名、目录名和 Java 包名（`org.dromara`）沿用原有命名，没有改动；对外显示的产品名为「神秘访客管理系统」。

## 技术栈

版本以仓库内文件为准：`pom.xml`、`web/package.json`、`user-ui/package.json`。

| 部分 | 技术与版本 |
|---|---|
| 后端 | Java 21、Spring Boot 4.1.3（Tomcat 11、Jackson 3）、Maven（`./mvnw`，Maven 3.9.9） |
| 后端主要组件 | MyBatis-Plus 3.5.17、Sa-Token 1.45.0、Redisson 4.6.1、Lock4j 2.2.7、Hutool 5.8.47、SpringDoc 3.0.3、dynamic-datasource 4.6.0、JustAuth 1.16.7、PostgreSQL 驱动与 Flyway（随 Boot 管理） |
| 数据库与缓存 | PostgreSQL、Redis |
| 后台前端 `web/` | Vue 3.5.44、Vite 6.3.2、TypeScript 5.8、Element Plus 2.11.9、Pinia 3.0.2、Vue Router 4.5.0、ECharts 5.6.0、Vitest 3.1.2，包管理器 pnpm 11.2.2，Node >= 18.18（CI 脚本按 Node 22 检查） |
| 移动端 `user-ui/` | Vue 3.5、Vite 6、TypeScript 5.6、Vant 4.9、Pinia 2.3、Vue Router 4.5，包管理器 npm |

## 目录结构

```
mystery
├── sparkone-admin/            后端启动入口（含 application*.yml、Flyway 迁移、env-example.properties）
├── sparkone-common/           公共模块（core、web、mybatis、redis、satoken、security、tenant、social、oss、excel 等）
├── sparkone-modules/
│   └── sparkone-system/       系统管理与租户
├── web/                       后台前端（登录、系统管理、租户管理、系统监控）
├── user-ui/                   移动端（登录、首页、个人中心的外壳）
├── script/
│   ├── ci/                    检查脚本，入口 ci.sh，用法见 script/ci/README.md
│   ├── local/                 本地环境脚本（建库、启动、冒烟）
│   ├── security/              依赖漏洞扫描的放行清单
│   └── sql/ops/               只针对特定环境的数据脚本，不进 Flyway
├── deploy/nginx/              反向代理配置示例
├── docs/                      ARCHITECTURE.md（模块地图）、mystery/（神访需求与方案）、框架文档
├── devlog/                    开发日志，规则和模板见 devlog/README.md
├── .claude/skills/            项目内置技能：mystery-coding（编码）、mystery-testing（测试）
├── AGENTS.md                  AI 协作规则（CLAUDE.md 是指向它的入口）
├── CODE_RULES.md              开发规范
└── CHANGELOG.md               变更记录
```

## 本地启动

### 环境准备

需要 JDK 21、Node、pnpm（后台前端）、npm（移动端）、可访问的 PostgreSQL 和 Redis。Maven 不用另装，使用仓库里的 `./mvnw`。

后端的连接信息、密钥全部通过环境变量注入，变量清单和说明见 `sparkone-admin/src/main/resources/env-example.properties`。几条必须知道的规则：

- 开发库为内网 PostgreSQL 上的新库 `mystery-local`，`DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 通过环境变量提供，不要写进仓库。
- Redis 的库序号以 `application-dev.yml` 为准，密码通过 `REDIS_PASSWORD` 提供。
- `SA_TOKEN_JWT_SECRET` 和 `SOCIAL_STATE_SECRET` 必填，长度不少于 32 字符，可用 `openssl rand -base64 48` 生成；缺失或使用公开默认值时应用拒绝启动。
- 本地配置、凭据不要提交；模板见上述 `env-example.properties`。

### 后端

```bash
./mvnw -B -DskipTests package -P dev     # 打包
script/local/start-admin.sh <env文件>     # 用仓库外的 env 文件启动，监听 8084
script/local/smoke.sh                    # 冒烟：租户列表、登录、菜单、用户列表
```

也可以在 IDE 中直接运行 `sparkone-admin` 的启动类 `org.dromara.DromaraApplication`，环境变量在运行配置里设置。数据库表由 Flyway 在启动时自动创建，不要手工执行 SQL。

### 后台前端（web）

```bash
cd web
pnpm install --frozen-lockfile
pnpm dev            # 开发服务，默认端口 3000，接口前缀 /dev-api，代理到 localhost:8084
pnpm test           # 单元测试
pnpm build:prod     # 生产构建
```

### 移动端（user-ui）

```bash
cd user-ui
npm ci
npm run dev         # 开发服务，端口 4000
npm run build       # 类型检查并构建
npm run check:ui    # 样式规范检查
```

## 检查命令

所有检查集中在 `script/ci/ci.sh`，不依赖具体的 CI 平台，本机可直接运行：

```bash
script/ci/ci.sh all                  # 全部检查（不含 flyway-it）
script/ci/ci.sh --skip-net all       # 断网时跳过依赖漏洞扫描和前端 audit
script/ci/ci.sh backend              # 打包并用 dev、prod 两套 profile 跑单元测试
script/ci/ci.sh migration-guard      # 检查已有迁移脚本是否被改动
```

依赖要求、全部子命令（web、user-ui、scan、flyway-it 等）和 pre-push hook 的用法见 `script/ci/README.md`。

## 数据库迁移规则

- 使用 Flyway，迁移脚本放在 `sparkone-admin/src/main/resources/db/migration/`，应用启动时自动执行。
- 基线已重写为只含 23 张系统表（`sys_*`）及其初始数据；神秘访客业务表以后各自加增量脚本。
- **已有的迁移脚本不可修改、删除或重命名**，要改就新增脚本；`script/ci/ci.sh migration-guard` 会检查。
- 命名、事务、菜单与字典数据、租户字段等写法见 `CODE_RULES.md` 第 3 节。
- 只针对特定环境的数据脚本放 `script/sql/ops/`，不进 Flyway。

## 开发规范

部署与上线见 `docs/deploy/部署手册.md`（配套 `上线检查清单.md`、`人工验收清单.md`）。

见 `CODE_RULES.md`。用 AI 开发时的规则见 `AGENTS.md`，模块地图见 `docs/ARCHITECTURE.md`，开发日志见 `devlog/`。框架改动与神访业务改动分开提交，框架改动的提交 scope 用 `framework`。测试规则见 `docs/测试规范.md`，测试执行技能见 `.claude/skills/mystery-testing/`。

## 遗留事项

- **Spring Boot 4.1 的开源维护到 2027-07。** 2026-12-13 已从 3.5 升级，过程见 `docs/plans/2026-12-13-spring-boot-4-升级规划.md`；升到 4.2 需在 2027 年上半年排期。JustAuth 3、fastexcel 换 Fesod、Redis 序列化的类型白名单尚未处理。
- **管理员初始密码是上游公开的默认值。** 基线数据里的管理员账号、`sys_client` 和 `sys_oss_config` 的示例值都是上游公开的默认值，部署后必须立即修改；对外开放的环境尤其不能跳过。
- 后台首页只保留系统级统计，原有的业务统计项和「数据报表」页面已删除。
- 考试准入以后先用人工标记，本框架不含考试功能。
