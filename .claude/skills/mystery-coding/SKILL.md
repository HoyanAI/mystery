---
name: mystery-coding
description: mystery（神秘访客管理系统）仓库的编码技能。在本仓库新增或修改后端模块、接口、实体、Flyway 迁移脚本、菜单与权限、后台前端页面（web，Element Plus）或移动端页面（user-ui，Vant）时使用。先按任务类型读对应的 references，再读参照文件，按既有写法生成代码。只讨论方案、不写代码时不需要加载。
---

# mystery 编码

全仓底线在根目录 `AGENTS.md`，这里只讲具体怎么写。写代码前先做两件事：

1. 按下表读对应的参考文件。
2. 打开参考文件里指明的“参照文件”，照着它的写法写。本仓库的写法以现有代码为准，不要凭其他项目的习惯写。

| 任务 | 先读 |
|---|---|
| 新建一个后端业务模块 | `references/new-module.md` |
| 新增或修改增删改查接口、实体、Mapper | `references/backend-crud.md` |
| 新增表、字段、菜单、字典、权限 | `references/migration-and-menu.md` |
| 后台前端页面 | `references/web-page.md` |
| 移动端页面 | `references/user-ui-page.md` |

## 通用规则

- 神访的业务含义、实体属于哪一层、状态怎么流转，以 `docs/mystery/02-实体与闭环梳理.md` 为准。问卷相关以 `docs/mystery/05-问卷模块方案_form-create.md` 为准。方案里没写的，先问，不要自己定。
- 一个功能通常要同时动四处：迁移脚本、后端、前端接口定义、前端页面。菜单和权限码要在这四处保持一致。
- 框架改动和神访业务改动分开提交。动了 `sparkone-common`、`sparkone-system`、登录、租户、两个前端的公共外壳，就算框架改动。
- 写完按 `AGENTS.md` 第 1 节跑对应的校验命令，再按第 3 节判断要不要写 devlog。

## 不要做的事

- 不要为了省事在业务代码里写 `tenant_id` 条件，也不要用 `TenantHelper.ignore` 包住整个方法。
- 访问员不放进后台用户表 `sys_user`，用神访自己的 `gs_visitor`。客户账号放在 `sys_user`、归属品牌租户，门店授权在服务层显式过滤，不依赖 `@DataPermission`。详见 `docs/mystery/06-账号与租户方案.md`。
- 不要让神访业务代码直接读写 `sys_*` 表。需要用户、部门等信息时调用系统模块的服务接口。
- 不要在后台前端里引入第二套组件库来写普通页面。问卷设计器是唯一的例外，它依赖的组件库只在设计器页面按需加载。
