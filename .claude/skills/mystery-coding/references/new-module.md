# 新建后端业务模块

## 命名

| 项 | 规则 | 例子 |
|---|---|---|
| 模块目录 | `sparkone-modules/sparkone-<模块>` | `sparkone-modules/sparkone-mystery` |
| 包名 | `org.dromara.<模块>` | `org.dromara.mystery` |
| 表前缀 | 模块自己的前缀，不用 `sys_` | `gs_store`、`gs_task` |
| 接口路径 | `/<模块>/<资源>` | `/mystery/store` |
| 权限码 | `<模块>:<资源>:<动作>` | `mystery:store:list` |

神访是拆成一个模块还是多个模块、表前缀用什么，目前没有定。第一次建模块前先向负责人确认，定下来后把结果写进 `docs/ARCHITECTURE.md`。

## 包结构

照 `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/` 的结构建：

```
controller/     接口
service/        服务接口
service/impl/   服务实现
mapper/         Mapper 接口
domain/         实体
domain/bo/      入参对象
domain/vo/      返回对象
job/            定时任务
```

Mapper 的 XML 放 `src/main/resources/mapper/<模块>/`。

## 必须同时改的 6 处

缺任何一处都不会编译报错，但运行时接口 404 或找不到 Mapper。

| 位置 | 改什么 |
|---|---|
| `sparkone-modules/pom.xml` | `<modules>` 里加模块 |
| 根 `pom.xml` | `dependencyManagement` 里加模块的版本条目，照 `sparkone-system` 那一条写 |
| `sparkone-admin/pom.xml` | 加对模块的依赖 |
| `sparkone-admin/src/main/resources/application.yml` | `mybatis-plus.mapperPackage` 追加 `org.dromara.<模块>.mapper`；`typeAliasesPackage` 追加 `org.dromara.<模块>.domain`。多个包用逗号分隔 |
| 同一文件 | `springdoc.group-configs` 追加一个分组，`packages-to-scan` 写模块的包 |
| `sparkone-common/sparkone-common-mybatis/src/main/resources/common-mybatis.yml` | `mapperPackage` 同步追加。这是缺少主配置时的兜底值 |

模块自己的 `pom.xml` 照 `sparkone-modules/sparkone-system/pom.xml` 写，按需依赖 `sparkone-common-*`，并依赖 `sparkone-system`（需要用户、部门、租户服务时）。

## 配置

- 模块自己的配置段写在 `application.yml`，带默认值。密钥、地址等用环境变量占位，并在 `env-example.properties` 里补上说明。
- 新功能默认关闭，用配置开关开启。
- 平台级的表（不带 `tenant_id`）要加入 `application.yml` 的 `tenant.excludes`。

## 建完后的核对

1. `./mvnw -B -DskipTests package -P dev` 通过。
2. 启动后访问模块的一个列表接口，返回 200 而不是 404。
3. 在 `docs/ARCHITECTURE.md` 第 2 节加一行，并登记菜单编号区段。
4. 这属于模块级新增，要写 devlog。
