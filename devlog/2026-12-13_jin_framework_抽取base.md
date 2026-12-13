# 2026-12-13 | framework | 从 SparkOne 抽取只含框架的 base

- 作者：jin
- 模块：framework
- 影响路径：全仓；重点是 `sparkone-admin/src/main/resources/db/migration/`、`application*.yml`、`sparkone-modules/sparkone-system/src/main/java/org/dromara/system/job/SchedulingConfig.java`
- 关键词：抽取、基线、`mystery-local`、`mystery_it`、`@EnableScheduling`、`dev.properties`、`X-Tenant-Code`、`CacheUtils`

## 背景与改了什么
- 神访系统需要一个带多租户的框架起步。从 SparkOne 培训考试仓库 `next-wsy` @ `9249c0b1` 导出快照，删除考试、学习、知识库问答、语音四个业务模块，不带历史，彻底分家。
- 数据库基线重写为 2 个脚本，只含 23 张系统表；菜单只留系统管理、租户管理、系统监控。
- 完整的决策记录和验证结果在 `docs/mystery/01-独立仓库抽取规划.md`。

## 为什么选这个方案
- 最终选择：以上一代 SparkOne 为基础。它现成带多租户、Flyway、Element Plus 后台和 Vant 移动端，问卷组件 form-create 的设计器自身就依赖 Element Plus。
- 没选：新一代 SparkOne（Spring Boot 4.1 加 vben5）。它没有多租户模块，上游在新版本里删掉了。比较过程见 `docs/mystery/03-开发框架选型.md`。
- 没选 `main` 和 `next` 作基线：升级和安全加固只在 `next-fdz`、`next-wsy` 上，没有合回主干。

## 踩坑与代码外的约定
- 定时任务的全局开关原本由考试和学习模块提供。删掉后租户通讯录同步不会运行，所以在系统模块补了 `SchedulingConfig`。不要删它。
- 开发配置原本读 `~/.sparkone/dev.properties`，沿用会连到培训考试项目的库。已改成 `~/.mystery/dev.properties`。
- 替换迁移脚本后第一次空库测试失败，原因是 `target/classes` 里还留着旧脚本。改迁移脚本后要先清理构建产物。
- 租户管理员登录成功后所有请求返回 401，原因是非默认租户的请求必须带 `X-Tenant-Code` 请求头，正常由反向代理注入。本地调接口要自己加。
- 启动模块有 5 个测试用例在原始代码上就报错（模拟 `CacheUtils` 时静态初始化失败），不是抽取引入的，记在 `docs/测试问题跟踪.md`。
- 数据库主机上还有其他项目的库（例如 `sparkonev2`）。本项目只用 `mystery-local` 和 `mystery_it`。
- 业务方口头确认：租户另建；考试准入先由前台手工标记；语音模块不带。
- 待办：Spring Boot 3.5 已停止开源维护，升级到 4.1 需单独排期；内部员工跨租户的方案尚未设计。

## 同步核对
- [x] 已核对 `docs/ARCHITECTURE.md`：本次新建，启动入口和定时任务开关两行已挂上本文件名
