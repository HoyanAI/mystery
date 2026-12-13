# 依赖漏洞扫描

`osv_scan.py` 读取 Maven 运行时依赖清单，调用 [OSV.dev](https://osv.dev) 查询漏洞。只用 Python 标准库，需要能访问 `api.osv.dev`。

## 用法

```bash
# 1. 生成依赖清单（扫描时跳过项目自身模块 org.dromara:sparkone-*）
./mvnw -B -q -DskipTests -pl sparkone-admin -am compile dependency:list \
  -DincludeScope=runtime -DoutputFile=$PWD/target/deps-runtime.txt

# 2. 扫描
python3 -I script/security/osv_scan.py target/deps-runtime.txt

# 常用选项
python3 -I script/security/osv_scan.py target/deps-runtime.txt \
  --json target/osv.json \
  --fail-on HIGH \
  --allowlist script/security/osv-allowlist.txt
```

- 输出：汇总行（依赖数、有漏洞组件数、各级别漏洞数）和按严重程度排序的组件表。
- 同一组件内，GHSA 与其对应 CVE 按别名合并，只计一条。
- 严重程度取自 `database_specific.severity`（CRITICAL/HIGH/MODERATE/LOW），缺失时记为 UNKNOWN。
- 修复版本取自 `affected[].ranges[].events[].fixed`，只统计包名匹配的条目。
- `--json`：写出完整明细（package、version、id、cve、severity、fixed、summary、aliases）。
- `--fail-on {CRITICAL,HIGH,MODERATE,LOW}`：存在达到该级别的未豁免漏洞时退出码为 1。
- `--allowlist FILE`：每行一个漏洞 ID 或 CVE，`#` 为注释；命中的漏洞照常显示，但不计入失败。
- 退出码：0 通过，1 触发 `--fail-on`，2 输入无效；网络失败时脚本报错并以非 0 退出。

## CI 流水线（T5.1）

CI 不依赖 GitHub（D-07 修订），统一入口是 `script/ci/ci.sh`，用法见 `script/ci/README.md`。其中和本目录相关的是 `scan` 子命令：先生成运行时依赖清单，再执行 `osv_scan.py --fail-on HIGH --allowlist script/security/osv-allowlist.txt`，结果写到 `target/ci/osv.json`。

### allowlist 策略

- `osv-allowlist.txt` 的每个条目必须写明执行规划里的风险编号（`R-xx`）和理由，没有风险编号的条目不允许合入。
- 条目写 OSV 报告里的 CVE 或 GHSA 编号；豁免的漏洞仍显示在报告里，只是不触发失败。
- 风险关闭（升级、移除依赖）时同步删除条目；有前提条件的豁免要把前提写在注释里。
- 新出现的 HIGH 及以上漏洞默认让 CI 失败：要么升级修复，要么走风险登记后再加条目。

### 以后加入 Flyway 集成测试（T3.7 之后）

1. T3.7 把集成测试放进 Maven profile `it`，连接局域网 PostgreSQL 上的专用空库 `mystery_it`（本机没有 Docker，不用 Testcontainers）。
2. 用 `script/ci/ci.sh flyway-it <env文件>` 执行，或者用 `script/ci/ci.sh all --with-it <env文件>` 把它带进全量检查。
