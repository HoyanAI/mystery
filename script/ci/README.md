# CI 脚本

CI 不依赖 GitHub（D-07 修订）。所有检查都集中在 `ci.sh` 一个入口里，本机可以直接运行；接入任何 CI 平台时，也只需要调用它。

## 依赖

| 工具 | 版本 | 用于 |
|---|---|---|
| JDK | 21 | backend、scan、flyway-it |
| Node | 22 | web、user-ui |
| pnpm | 以 `web/package.json` 的 `packageManager` 为准；版本不符时自动改用 `corepack pnpm` | web |
| python3 | 3.x，只用标准库 | scan |
| git | — | migration-guard |

Maven 不需要另外安装，脚本使用仓库里的 `./mvnw`。

## 用法

```bash
script/ci/ci.sh all                       # 全部检查（不含 flyway-it），某一项失败也会继续跑完，最后汇总
script/ci/ci.sh --skip-net all            # 断网时用：跳过 scan 和两个前端的 audit
script/ci/ci.sh backend                   # 打包，再用 dev、prod 两个 profile 各跑一遍单测
script/ci/ci.sh scan                      # 依赖漏洞扫描：发现高危及以上就失败，已接受的风险见 script/security/osv-allowlist.txt
script/ci/ci.sh web                       # 安装、测试、构建、audit（高危及以上失败）
script/ci/ci.sh user-ui                   # 安装、测试（npm test，有就跑）、构建、audit（高危及以上失败）
script/ci/ci.sh migration-guard [基准]    # 禁止改动已有的 V*.sql；新增脚本须符合命名，版本号须大于基准分支上的最大值
script/ci/ci.sh flyway-it <env文件>       # Flyway 空库集成测试
script/ci/ci.sh all --with-it <env文件>   # 全部检查，加上 flyway-it
```

- 退出码为 0 表示通过。报告和日志都在 `target/ci/`，包括 `osv.json`、`deps-runtime.txt`、`<步骤>.log`。surefire 报告仍然在各模块的 `target/surefire-reports/` 下。
- `migration-guard` 不传基准时，依次尝试 `next`、`origin/next`、`main`、`origin/main`，用第一个存在的分支，从它和当前分支的分叉点开始比较。
- 需要外网的步骤：scan（访问 `api.osv.dev`）和 audit（访问 npm registry）。断网时这些步骤会失败；要跳过请加 `--skip-net`。
- `flyway-it` 的 env 文件必须指向专用库 `mystery_it`（D-11），其他库名会被拒绝。连接信息只从 env 文件读取，不会使用当前 shell 里已有的连接变量。

## 推送前自动检查（可选）

```bash
script/ci/install-hooks.sh           # 安装 pre-push hook：推送前执行 migration-guard 和 backend
script/ci/install-hooks.sh --remove  # 卸载
```

临时跳过：`git push --no-verify`。

## 接入其他 CI 平台

流水线里只写一行，不要在平台配置里重复写检查逻辑：

```bash
script/ci/ci.sh all
```

例如 Jenkins 的 `sh 'script/ci/ci.sh all'`，GitLab CI 的 `script: [script/ci/ci.sh all]`。归档 `target/ci/**` 和 `**/target/surefire-reports/**` 即可。

- `python3 script/local/perf_100q.py [--repeat N]`：百题问卷接口性能检查（发布、下发、保存、提交、审核、放行、报告、汇总的耗时，超阈值退出码非 0）；依赖应用已在 `BASELINE_URL` 运行，只写开发库。
- `python3 script/ops/prod_config_check.py <env 文件>`：生产环境变量静态检查（只读文件、不打印密钥值，有不通过项退出码非 0）；`--self-test` 用内置样例自测。
