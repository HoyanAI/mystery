# Windows 本地测试数据库

> 本文记录原仓库一位开发者的 Windows 本机测试实例（库名、账号、Redis 库序号均为原仓库当时的取值），在 mystery 中仅作搭建本机测试库的参考。mystery 的开发库与连接方式见根目录 `README.md`，Redis 库序号以 `application-dev.yml` 为准。

2026-11-02：使用本机已安装的 PostgreSQL 17 二进制创建独立测试实例，不使用系统服务 `postgresql-x64-17` 的现有数据目录。

| 项目 | 值 |
|---|---|
| 地址 | `127.0.0.1:5434`，只监听本机 |
| 数据库 | `sparkone_reorg` |
| 应用账号/库所有者 | `sparkone_test`，无超级用户、建库、创建角色权限 |
| 数据目录 | `%LOCALAPPDATA%\SparkOne\postgresql-17\data` |
| 日志 | `%LOCALAPPDATA%\SparkOne\postgresql-17\postgresql.log` |
| 应用密码 | `%USERPROFILE%\.sparkone\dev.properties` 的 `DB_PASSWORD`，随机生成，文件位于仓库外 |
| 实例管理员连接信息 | `%USERPROFILE%\.sparkone\postgresql-17-admin.properties`，位于仓库外，业务数据源不使用管理员账号 |
| Flyway 连接 | 独立使用本机 `postgres` 迁移账号；`FLYWAY_*` 写入仓库外 `dev.properties`，业务连接仍为普通 `sparkone_test` |

该实例用于需要隔离数据的本机回归测试。开发环境默认数据库配置在 `sparkone-admin/src/main/resources/application-dev.yml`；需要使用此本机实例时，通过仓库外 `dev.properties` 或环境变量设置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`。不要把私有配置复制进 Git。

## 启停

实例使用当前用户启动，不注册 Windows 服务，不修改已有 PostgreSQL 服务。电脑重启后，先在 PowerShell 启动：

```powershell
$pgBin = 'C:\Program Files\PostgreSQL\17\bin'
$qaInstance = Join-Path $env:LOCALAPPDATA 'SparkOne\postgresql-17'
& "$pgBin\pg_ctl.exe" -D "$qaInstance\data" -l "$qaInstance\postgresql.log" -w start
& "$pgBin\pg_isready.exe" -h 127.0.0.1 -p 5434
```

只在需要停止本测试实例时执行：

```powershell
& 'C:\Program Files\PostgreSQL\17\bin\pg_ctl.exe' -D "$env:LOCALAPPDATA\SparkOne\postgresql-17\data" -m fast -w stop
```

## 建表与使用

数据库最初创建为空 schema；本次启动排障已通过当前代码的 Flyway 建表和装载种子数据。不手动执行归档 SQL，不用旧 jar 初始化。

### Flyway 基线需要的特殊权限

V1 第9行创建 `varchar → timestamptz` 隐式转换，PostgreSQL要求拥有内置源类型或目标类型。普通数据库所有者也不能执行；因此“账号可建表”不足以证明基线能跑。该错误会沿 `flywayInitializer → sysTenantMapper → tenantBrandService → tenantResolveFilter` 传播，最终显示 Web 服务无法启动。

针对本机独立实例运行一次（可重复运行，不改库、不清数据）：

```powershell
& .\script\local\configure-local-flyway.ps1
```

脚本从既有仓库外管理员文件配置 `FLYWAY_URL/USER/PASSWORD`，并生成 `%USERPROFILE%\.sparkone\flyway\afterMigrate.sql`。dev使用独立迁移连接执行原有V1–后续迁移，回调给 `sparkone_test` 授予业务表的增删改查和序列权限。应用账号不提升为超级用户，不修改V1校验和，不执行baseline/repair或重建库。这里只配置本机测试实例，不改变prod连接方式。

排障中实际启动在迁移成功后又报 `SOCIAL_STATE_SECRET` 缺失。本机没有既有JWT/state密钥配置，因此已在仓库外 `dev.properties` 补充随机 `SA_TOKEN_JWT_SECRET`、`SOCIAL_STATE_SECRET`；没有轮换已配置值。Redis密码复用本机已验证的配置，应用使用已核实为空的DB9和`redisson.keyPrefix=sparkone-reorg:`，未更改Redis服务或清空数据。

最初连接验证：应用账号能够通过密码认证连接正确库、事务内建表/插入/查询再回滚；当时public表数为0。最初使用缓存的Boot 3.5.4加载器做连接检查，未验证应用启动。

## 本次修复验证（2026-11-02）

- 使用项目实际版本Boot 3.5.16、Spring 6.2.19、Flyway 11.7.2、PostgreSQL JDBC 42.7.14执行真实迁移：五个脚本全部成功，validate成功，第二次migrate执行数为0。V1和其他已提交迁移均未修改。
- 普通`sparkone_test`仍然不是超级用户；所有迁移表具备业务增删改查权限；admin种子可读。对`sys_config`做增改删后事务回滚，无业务测试行残留。
- 用IDE对应的`compile`生命周期构建全部30个模块并生成运行时classpath：`BUILD SUCCESS`。未运行单元测试，不把跳过计作通过。
- 实际运行`org.dromara.DromaraApplication`，dev profile、临时监听`127.0.0.1:18084`：日志`Started DromaraApplication in 38.246 seconds`及`SparkOne启动成功`；HTTP访问受保护接口返回业务`code=401`。无租户头请求tenant/list返回403符合Controller仅允许`X-Tenant-Code: root`的规则。
- 本轮测试进程已停止，未占用IDE默认8084；数据库仍在5434运行。现可直接在IDE重新运行`DromaraApplication`。
- 日志在`target/qa/startup-compile.log`、`startup-after-env.log`；可执行JAR重打包因离线缓存缺少插件依赖未完成，不影响已验证的IDE/classes启动方式。
