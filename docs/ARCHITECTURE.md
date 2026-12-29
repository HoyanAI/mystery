# 项目架构与模块总览

> **定位**：神秘访客管理系统。后端 Java 21 加 Spring Boot 4.1，单体应用；后台前端 Vue 3 加 Element Plus；移动端 Vue 3 加 Vant；数据库 PostgreSQL，迁移用 Flyway。
> **维护规则**：本文只描述此刻的现状，新增或调整模块时直接改对应的行，模块下线就删行，不写历史。历史原因在 `devlog/`。颗粒度到模块级，全文控制在 200 行以内。
> **检索边界**：基础模块索引暂未启用。按本表定位后用 `grep` 和读源码。与源码冲突时以源码为准，并顺手修正本文。

## 1. 运行结构

```mermaid
flowchart LR
    A["后台 web<br/>端口 3000"] --> N["反向代理<br/>按子域名注入租户代码"]
    B["移动端 user-ui<br/>端口 4000"] --> N
    N --> S["后端 sparkone-admin<br/>端口 8084"]
    S --> P["PostgreSQL"]
    S --> R["Redis"]
    S --> O["对象存储"]
```

本地开发时两个前端的开发服务直接代理到后端 8084，不经过反向代理。

## 2. 后端模块

| 模块 | 路径入口 | 核心职责 | 关联依赖和库表 | 长期约束和雷区 | 最近关键 devlog |
|---|---|---|---|---|---|
| 启动入口 | `sparkone-admin/` | 启动类、全部配置文件、Flyway 迁移脚本、登录与验证码接口、租户品牌接口、首页概览接口 | `application*.yml`、`db/migration/`、`env-example.properties` | 新增业务模块要在这里改依赖、包扫描和接口文档分组，清单见 `.claude/skills/mystery-coding/references/new-module.md`。开发配置从 `~/.mystery/dev.properties` 读私有配置 | `2026-12-13_jin_framework_开发前框架加固.md`、`2026-12-13_jin_framework_升级SpringBoot4.md` |
| 系统管理 | `sparkone-modules/sparkone-system/` 的 `controller/system` | 用户、角色、菜单、部门、岗位、字典、参数、通知、客户端、文件与存储配置 | `sys_user`、`sys_role`、`sys_menu`、`sys_dept`、`sys_post`、`sys_dict_*`、`sys_config`、`sys_notice`、`sys_client`、`sys_oss*` 及关联表 | 用户、角色、部门都归属租户。删除后台账号在事务提交后注销该账号的所有会话。菜单编号 1 到 2104 已占用（2104 是根节点下的“切换租户视角”按钮） | `2026-12-15_wsy_framework_删除用户注销旧会话.md` |
| 租户 | 同上，`SysTenant*`、`TenantSso*` | 租户、租户套餐、租户品牌、企业微信等单点登录配置与通讯录同步 | `sys_tenant`、`sys_tenant_package`、`sys_tenant_sso_config`、`sys_tenant_sso_sync_log` | 新建租户必须先有套餐。内部员工在默认租户 `000000`，持有 `system:tenant:switch` 的可通过请求头 `X-Tenant-Dynamic` 切换租户（判断在 `TenantHelper.canSwitchTenant`，租户列表接口与过滤器共用），本人资料与个人路由（`getInfo`、`getRouters`）只在查询时切回登录租户，权限仍取自员工在默认租户的角色。品牌菜单和权限由 `SysMenuMapper.xml` 按角色授权与所属租户套餐取交集。通讯录同步由 `system/job/TenantSsoSyncJob` 定时执行，默认关闭 | `2026-12-14_wsy_framework_品牌菜单与套餐.md`、`2026-12-14_wsy_framework_切品牌保留身份与菜单.md` |
| 系统监控 | 同上，`controller/monitor` | 操作日志、登录日志、在线用户、缓存监控 | `sys_oper_log`、`sys_logininfor`、Redis | 登录事件在请求结束前提取 IP、User-Agent 和客户端编号，监听器异步入库。缺少 User-Agent 时，在线用户和登录日志的浏览器、操作系统均记为 Unknown | `2026-12-15_wsy_framework_注册与登录日志.md`、`2026-12-15_wsy_framework_缺少浏览器标识的登录.md` |
| 大文件上传 | 同上，`SimpleOssController` | 接收大文件并转存到对象存储，文件经应用服务器中转，不是前端直传 | `simple-oss.*` 配置 | 默认存储地址是一个公司域名，使用前要改成实际地址。神访的大附件上传方案尚未确定是否沿用它 | |
| 第三方集成接口 | 同上，`controller/integration` | 供外部系统校验登录令牌、读取用户信息 | 路径 `/api/integration/**` | **当前已开放**：在 `security.excludes` 里且带 `@SaIgnore`，不登录即可调用，只要求查询参数里带一个有效令牌，会返回完整登录信息；令牌放在查询参数里会进访问日志。神访是否需要尚未确认，不需要就删除，需要就改为服务间凭证鉴权 | |
| 定时任务开关 | 同上，`system/job/SchedulingConfig` | 全局开启 Spring 定时任务 | | 删掉它所有 `@Scheduled` 任务都不会运行 | `2026-12-13_jin_framework_抽取base.md` |
| 神访业务 | `sparkone-modules/sparkone-gs/`，包 `org.dromara.gs` | 已建立：访问员注册、登录、实名认证与审核、平台黑名单、停用启用（`gs.visitor`）；门店库（`gs.store`）；客户账号与门店授权（`gs.customer`）；项目、问卷、版本与题目表、跳转与计分引擎（`gs.questionnaire`，引擎在 `engine/`，共用测试数据 `gs/questionnaire-vectors.json`）；轮次与名单（`gs.round`）、单店任务与调价（`gs.task`）、执行配置（`gs.config`）、审计日志（`gs.audit`）；邀请与派店、准入（`gs.invitation`、`gs.dispatch`）、邮件（`gs.mail`）、定时任务（`gs.job`）；访问员填写与作答（`gs.answer`）、附件与存储（`gs.attachment`，`gs.storage.mode` 选 S3 或本地模拟）；评分、审核流转与放行（`gs.review`，AI 判定 `gs.ai.mode`）；开放题口述转写（`gs.dictation`，`gs.speech.mode`）；报告与客户端（`gs.report`：门店报告、全国汇总、导出、上传的报告）；申诉（`gs.appeal`）；结算、工资表与附件保存期限清理（`gs.settlement`）；租户守卫 `GsTenantGuard`、门店范围 `GsStoreScope`；访问员端查询入口 `gs.common.VisitorScope`。派店确认按品牌、项目和访问员加事务锁，邀请时效取轮次快照。口述上传按本人已保存作答复核跳转 | `gs_visitor`、`gs_visitor_blacklist`（平台级，在 `tenant.excludes`）；`gs_store`、`gs_customer_profile`、`gs_customer_store`、`gs_project`、`gs_questionnaire`、`gs_questionnaire_version`、`gs_q_module`、`gs_q_question`、`gs_tenant_config`、`gs_round`、`gs_round_store`、`gs_task`、`gs_price_adjust`、`gs_audit_log`、`gs_mail_log`、`gs_task_reminder`、`gs_report_version`、`gs_report_file`、`gs_report_file_version`、`gs_appeal`、`gs_settlement_batch`（租户级），`gs_settlement_item`，`gs_invitation`、`gs_admission`、`gs_answer_sheet`、`gs_answer_item`、`gs_attachment`、`gs_dictation`（交叉数据）；身份证号加密存储，判重用 `id_card_hash`；访问员客户端 `sys_client` 编号 3 | 访问员接口只放 `/gs/m/**`，由 `VisitorAccessInterceptor` 隔离（G1）；已登录无租户直接查租户级表会被 `PlusTenantLineHandler` 拒绝（G2）。访问员短信：`gs.visitor.sms.*`，开发环境固定验证码 123456 | `2026-12-14_jin_gs_结算与完结.md`、`2026-12-16_lizi_gs_派店与手机作答.md` |

### 公共模块（`sparkone-common/`）

| 模块 | 核心职责 | 使用时要知道的 |
|---|---|---|
| `core` | 统一返回 `R`、异常 `ServiceException`、常量、工具类、对象转换 `MapstructUtils` | 日志脱敏字段清单在 `SystemConstants.EXCLUDE_PROPERTIES` |
| `web` | `BaseController`、全局异常处理、跨站脚本过滤、国际化 | Web 服务器是 Tomcat 11。上传超限的 413 JSON 由最外层的 `PayloadTooLargeFilter` 统一返回；CONNECT、TRACE、TRACK 由 `DisallowedMethodFilter` 拒绝 |
| `mybatis` | `BaseEntity`、`BaseMapperPlus`、分页 `PageQuery` 和 `TableDataInfo`、数据权限注解 | 数据权限用 `@DataPermission` 加在 Mapper 方法上 |
| `tenant` | 租户行级过滤、`TenantEntity`、`TenantHelper`、按请求头解析租户 | 不带 `tenant_id` 的表要加入 `tenant.excludes` |
| `satoken`、`security` | 登录态 `LoginHelper`、权限校验、免登录路径 | 登录映射和会话以共享 Redis 为准，Caffeine 仅缓存键搜索结果。免登录路径在 `security.excludes` |
| `redis` | `RedisUtils`、`CacheUtils`、分布式锁 | `CacheUtils` 已改为调用时才取 `CacheManager`，单元测试里可直接模拟；不要再改回静态初始化取 Bean |
| `oss` | 对象存储客户端，按 `sys_oss_config` 表的配置创建 | 有私有上传方法，会校验对象确实是私有的 |
| `excel` | 导入导出，`ExcelUtil` | 导出字段用 `@ExcelProperty` 标注在 `*Vo` 上 |
| `log` | 操作日志注解 `@Log`、登录事件 `LogininforEvent` | 请求与操作日志按公共清单排除密码和短信码，参数绑定失败仅记错误数量 |
| `encrypt`、`sensitive` | 接口加解密 `@ApiEncrypt`、字段加密 `@EncryptField`、返回值脱敏 `@Sensitive` | 字段加密已开启（AES，密钥 `MYBATIS_ENCRYPT_PASSWORD`，启动时校验）。有加密数据后不能换密钥；加密字段只能做等值查询。开发环境接口加密默认关闭 |
| `idempotent`、`ratelimiter` | 防重复提交 `@RepeatSubmit`、限流 `@RateLimiter` | |
| `mail`、`sms`、`sse` | 邮件、短信、服务端推送 | 默认都关闭，通过环境变量开启 |
| `social` | 第三方登录 | 依赖的 JustAuth 版本较旧。其中 `XcxAuthStrategy` 的 `loadUserByOpenid` 是空实现；基线里没有客户端授予 `xcx` 登录方式，所以目前调不到。**不要给客户端加 `xcx`，启用前必须先实现并评审** |
| `translation`、`json`、`doc`、`bom` | 字段翻译、序列化配置、接口文档、依赖版本清单 | Jackson 3（`tools.jackson`），开启了 `spring.jackson.use-jackson2-defaults`。翻译修改器以 `JacksonModule` Bean 注册 |

## 3. 前端

| 模块 | 路径入口 | 核心职责 | 长期约束和雷区 |
|---|---|---|---|
| 后台 | `web/` | 登录、系统管理、租户管理、系统监控、首页概览 | 包管理器 pnpm。列表遵循[导航与列表布局](../devlog/2026-12-29_lizi_framework_后台导航与列表布局.md)。路由由后端菜单下发，组件路径对应 `src/views/`。侧栏、角色和套餐共用[项目菜单分组](../devlog/2026-12-24_lizi_framework_项目菜单授权树.md)，授权仍用原菜单编号。接口定义在 `src/api/<模块>/<资源>/`，每个资源一个 `index.ts` 和一个 `types.ts`。神访问卷设计器（`views/gs/questionnaire/designer.vue`）依赖 form-create，只在该页加载（`gs-designer` 分包）；依赖审计有一条已评估例外，见 `pnpm-workspace.yaml` 的 `auditConfig` |
| 移动端 | `user-ui/` | 访问员端：注册、登录（密码、短信）、首页占位、个人中心 | 包管理器 npm。登录的是访问员（授权类型 `visitor_password`、`visitor_sms`，单独的 clientId），不带租户、不显示租户品牌，只能调 `/gs/m/**` 和 `/auth/**`。样式必须用设计令牌 |

## 4. 脚本与部署

| 模块 | 路径入口 | 核心职责 | 长期约束和雷区 |
|---|---|---|---|
| 检查脚本 | `script/ci/` | 后端、前端、依赖扫描、迁移守卫、空库迁移测试的统一入口 `ci.sh` | 空库迁移测试只能连 `mystery_it`，会先清空该库 |
| 本地脚本 | `script/local/` | 清库、执行 SQL、启动、冒烟、接口探测 | `init-db.sh` 会清空整个库 |
| 依赖扫描 | `script/security/` | 漏洞扫描和豁免清单 | 豁免清单里每条都要写理由 |
| 环境数据脚本 | `script/sql/ops/` | 只针对某个环境的数据脚本，不进 Flyway | |
| 反向代理示例 | `deploy/nginx/` | 按子域名解析租户并注入请求头 | 域名是占位符 |

## 5. 神访业务模块（零版已建立，菜单区段如下）

神访只建一个后端模块 `sparkone-modules/sparkone-gs`（包 `org.dromara.gs`），下面每个规划子域是它的一个子包，如 `org.dromara.gs.store`。建立后把对应的行移到第 2 节，填上实际路径。

菜单编号从 20000 起，每个子域占 1000 个，每个页面占 20 个。账号与租户的方案见 `docs/mystery/06-账号与租户方案.md`。

| 规划子域 | 职责 | 数据层级 | 菜单编号区段 |
|---|---|---|---|
| 访问员 | 注册、认证、黑名单、执行统计 | 平台级，不带租户 | 20000–20999（已用 20000–20042、20060–20063） |
| 门店 | 门店库、名单导入与匹配。仅有列表与修改权时，修改表单依赖[列表的完整门店字段](../devlog/2026-12-15_wsy_gs-store_门店修改的空状态与回填权限.md) | 租户级 | 21000–21999（已用 21000–21026） |
| 客户账号与授权 | 客户账号、可见门店与附件权限。授权回填和选店使用 [gs:customer:auth 专用查询](../devlog/2026-12-15_wsy_gs-customer_客户改密与授权查询.md)，仅返回原授权编号及启用店必要字段 | 租户级 | 22000–22999（已用 22000–22025） |
| 问卷 | 项目详情的问卷树、宽版设计器、草稿自动保存、[版本名称与按轮次换版](../devlog/2026-12-23_lizi_gs_问卷换版计分与放行权限.md)、题目表、发布编译、计分。列表按整卷开关和版本号区分[草稿、已发布与停用](../devlog/2026-12-22_lizi_gs_问卷草稿与发布状态.md)。详见[三模块改版](../devlog/2026-12-22_lizi_gs_项目详情待测门店与问卷改版.md)、[导题模板和滑块](../devlog/2026-12-25_lizi_gs_滑块导入与模块入口.md) | 租户级 | 23000–23999（已用 23000–23028、23040–23046、23060） |
| 考试 | 通识考试与项目考试的试卷、版本、培训材料（`gs.exam`），访问员端在 `/gs/m/exams`，方案见 `docs/mystery/09-访问员考试方案.md`，[设计取舍](../devlog/2026-12-27_jin_gs-exam_访问员考试.md)。通识试卷存默认租户，后台读写必须经过 `GsExamSpace`。准入通过统一由 `GsAdmissionService` 写入。项目考试按轮次、本人资格续考，查看材料需成功显示后确认，缓存按访问员隔离，见[考试问题修复](../devlog/2026-12-28_lizi_gs-exam_考试问题修复.md) | 租户级，考试记录是交叉数据 | 项目考试按钮用 23025–23028，通识考试用 20060–20063 |
| 轮次与任务 | 轮次、共用待测门店抽屉、草稿基准价、单店任务、邀请、准入记录。项目详情与独立派店共用 `GsDispatchProgress`，按有效邀请和承接情况在分页前[统计并筛选阶段](../devlog/2026-12-29_lizi_gs_B端业务页面与派店统计.md)，取消任务仅保留在全部视图。支持[同轮多店邀请同一人](../devlog/2026-12-25_lizi_gs_批量派店.md)，选人时按邀请权限显示手机号，前台确认时 `GsRepeatRule` 仍限制同轮一人一店，跨轮限制取发布快照。待调价审批独立筛选，不计入任务进度，只有[平台超管可自审](../devlog/2026-12-24_lizi_gs_超管调价自审.md)。 | 租户级，邀请和准入记录是交叉数据 | 24000–24999（已用 24000–24101） |
| 答卷与评分 | 访问员按[本次可见题目统计进度](../devlog/2026-12-25_lizi_gs_访问员答题进度.md)，逐题确认后锁定，交卷后仅看任务摘要，审核可指定题目补正。单店任务按当前承接人查看草稿，隐藏题保留内部判定但不计分。选答题不计分。CK 退回后补正重交进入[待重评](../devlog/2026-12-24_lizi_gs_待重评状态.md)，与 QC 退回均由[同品牌有评分权限的 CK 共享待办并接手复核](../devlog/2026-12-24_lizi_gs_CK共享退回待办.md)。另见[逐题作答与补正](../devlog/2026-12-24_lizi_gs_逐题作答与补正.md)、[问卷换版与计分](../devlog/2026-12-23_lizi_gs_问卷换版计分与放行权限.md)和[内部退回提醒](../devlog/2026-12-24_lizi_gs_审核退回提醒.md) | 交叉数据 | 25000–25999（已用 25000–25043） |
| 报告与申诉 | 报告版本、[仅内部员工可查看的上传报告](../devlog/2026-12-25_lizi_gs_派店和报告可见范围.md)、申诉工单 | 租户级 | 26000–26999（已用 26000、26001、26020–26025、26040、26041、26060–26065） |
| 结算 | 结算条目默认查待结算。工资表[按轮次范围生成](../devlog/2026-12-29_lizi_gs_B端业务页面与派店统计.md)，批次可按批次号、轮次及生成时间查询并导出。 | 交叉数据 | 27000–27999（已用 27000–27042） |

## 6. 常用入口

- 启动说明：`README.md`
- 部署与上线：`docs/deploy/部署手册.md`（含上线检查清单、人工验收清单）
- 环境变量模板：`sparkone-admin/src/main/resources/env-example.properties`（真实值放 `~/.mystery/`，不入库）
- 数据库迁移：`sparkone-admin/src/main/resources/db/migration/`
- 定时任务：`sparkone-modules/sparkone-system/src/main/java/org/dromara/system/job/`；神访的 7 个定时任务在 `sparkone-modules/sparkone-gs/src/main/java/org/dromara/gs/job/`，总开关 `gs.job.enabled`（清单见 `docs/deploy/部署手册.md` 第 7 节）
- 项目内置技能：`.claude/skills/mystery-coding/`（编码）、`.claude/skills/mystery-testing/`（测试）
- 神访需求与方案：`docs/mystery/README.md`
- 开发库与测试库：`mystery-local`、`mystery_it`，Redis 开发用 5 号库
