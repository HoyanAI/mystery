# 迁移脚本、菜单、字典、权限

## 迁移脚本

位置：`sparkone-admin/src/main/resources/db/migration/`。应用启动时自动执行。完整规则在 `CODE_RULES.md` 第 3 节，这里列最容易错的：

| 规则 | 说明 |
|---|---|
| 命名 | `V{yyyyMMdd}.{开发者编号2位}{序号2位}__{模块}_{说明}.sql`，例如 `V20261220.0101__gs_store_init.sql`（jin 的编号是 01）。Flyway 版本号不能含字母，所以不用代号。按点分段逐段当数字比较，`1`、`2` 小于 `20261220.0101` |
| 版本号要递增 | 合入 `next` 前，新脚本的版本号必须大于 `next` 上已有的最大版本号。生产环境 `out-of-order` 为 false，乱序会导致上线失败。同一天内按“开发者编号加序号”排序，不按先后，版本号不够大就给未合入的脚本改名。`migration-guard` 会检查 |
| 不改旧脚本 | 已有脚本不能修改、删除、重命名，`script/ci/ci.sh migration-guard` 会检查。要改就新增脚本 |
| 只用 PostgreSQL 语法 | 不写 `BEGIN` 和 `COMMIT`，Flyway 会把每个脚本放进一个事务 |
| 表结构和数据回填放一起 | 加字段和给老数据赋值写在同一个脚本里 |
| 清理构建产物 | 改了迁移脚本后先执行 `./mvnw clean`，否则 `target/classes` 里的旧脚本还会被执行 |

写完后用空库验证：`script/ci/ci.sh flyway-it ~/.mystery/it.env`。它会清空 `mystery_it` 再从头执行全部脚本。

## 建表

参照 `V1__baseline_schema.sql` 里 `sys_post` 的写法。

租户级表的固定字段：

```sql
tenant_id   character varying(20) DEFAULT '000000'::character varying,
create_dept bigint,
create_by   bigint,
create_time timestamp without time zone,
update_by   bigint,
update_time timestamp without time zone,
```

- 主键是 `bigint`，由应用生成，不用自增序列。
- 需要逻辑删除的表加 `del_flag character(1) DEFAULT '0'::bpchar`。
- 平台级表不加 `tenant_id`，并把表名加入 `application.yml` 的 `tenant.excludes`。
- 每张表和每个字段都写 `COMMENT`。
- 租户级表的常用查询条件建索引时，把 `tenant_id` 放在索引的第一列。
- 问卷渲染结构、作答等内容不定的数据用 `jsonb` 类型。

## 菜单

菜单存在 `sys_menu`，后台的路由和按钮权限都由它决定。新增页面必须同时加菜单。

参照 `V2__baseline_seed.sql` 里岗位管理的那几行（编号 104 及其下的按钮）。

| 字段 | 目录 | 页面 | 按钮 |
|---|---|---|---|
| `menu_type` | `M` | `C` | `F` |
| `path` | 路由路径片段 | 路由路径片段 | `#` |
| `component` | 空 | `src/views/` 下的相对路径，不带 `.vue`，例如 `gs/store/index` | 空 |
| `perms` | 空 | `gs:资源:list` | `gs:资源:add` 等 |

规则：

- 编号固定，不用自动生成。框架已占用 1 到 2104，框架新增菜单从 2105 起顺延。神访从 20000 起，每个子域占 1000 个，区段登记在 `docs/ARCHITECTURE.md` 第 5 节。子域内每个页面占 20 个：页面本身用 20 的整数倍，按钮依次加 1。
- 插入语句末尾加 `ON CONFLICT (menu_id) DO NOTHING`。
- 页面的权限码与后端 `@SaCheckPermission`、前端 `v-hasPermi` 三处一致。
- 超级管理员自动拥有全部菜单。其他角色要在 `sys_role_menu` 里关联。
- **租户只能看到其套餐里勾选的菜单。** 新增菜单不会自动出现在已有租户里，需要更新 `sys_tenant_package.menu_ids`，再同步租户套餐。上线说明里要写这一步。

## 字典

- 类型在 `sys_dict_type`，取值在 `sys_dict_data`。框架已占用类型编号 1 到 12。
- 字典类型名用模块前缀，例如 `gs_task_status`。
- 只有“给人看的可选项”才做成字典，例如状态的显示文字。状态流转的判断用代码里的枚举，不依赖字典。
- 插入语句同样用固定编号加 `ON CONFLICT DO NOTHING`。

## 状态字段

神访的各实体状态见 `docs/mystery/02-实体与闭环梳理.md`。实现时：

- 后端定义枚举，状态变更集中在服务层的一个方法里，检查“当前状态是否允许变到目标状态”。
- 不要在多个地方直接 `update status`。
- 一个实体只存自己的状态。邀请、准入、申诉、结算各有各的表和状态，不要塞进单店任务的状态里。
