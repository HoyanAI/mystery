# 记录协议（v2）

`scripts/qa.py` 是本地记录器，只用 Python 标准库，不发请求、不操作页面。它能校验记录结构和证据文件，但不能证明观察本身真实。

## 计划与运行

```bash
python3 <skill>/scripts/qa.py coverage                  # 查看统计，校验清单是否全部归类
python3 <skill>/scripts/qa.py plan --tier 0,1 --scope '第二轮核心回归' --out target/qa/plan-r2.json
python3 <skill>/scripts/qa.py init --plan target/qa/plan-r2.json --run-dir target/qa/runs/r2
```

| `plan` 参数 | 含义 |
|---|---|
| 不带选择参数 | T0 + `--base` 以来受影响的套件 |
| `--tier 0,1` | 指定层级；`changed` 策略的套件只有受影响时才选入 |
| `--full` | 同时包含所选层级的 `changed` 套件 |
| `--suites I1-IDENTITY,X1-CORE-FAIL` | 指定套件 |
| `--cases RG-AUTH-03,RG-TEN-11` | 指定用例；已合并的用例自动指向主用例 |
| `--base <ref>` | 比较基准，默认 `HEAD`；分支范围需先自行算出 merge-base |

`init` 之前可以编辑计划。`init` 之后计划不可改，要扩大范围就新建 run，并在 `--scope` 里写上原 run。

**版本指纹只算产品代码，不含 `docs/` 和 `.claude/`**，所以写回清单不会让本轮结果过期。其他文件有改动时，`record` 会拒绝，需要新建 plan 和 run。指纹不含被 Git 忽略的文件、依赖和运行中的服务，这些要在 `context.json` 登记。

run 目录：`manifest.json`、`plan.json`、`context.json`、`events.jsonl`、`evidence/`。`results.json` 和 `report.md` 由事件生成，不是新证据。

## 环境登记

核实后编辑 `context.json`，不存秘密：

```json
{
  "runtime": {
    "verified": true,
    "fingerprint": "backend:<jar 或构建标识>;web:<标识>;user-ui:<标识>",
    "basis": "如何核对的进程、端口、产物与源码"
  },
  "capabilities": {"dom": {"status": "supported", "basis": "本次快照成功"}},
  "fixtures": [{"alias": "qa-paper", "id": "实际 ID", "owner": "本轮创建"}],
  "dependencies": {"oss": "stub:MinIO", "wecom": "unavailable"},
  "retained_data": [],
  "notes": []
}
```

未核对时 `verified` 保持 `false`。

## 登记检查结果

证据先存到 `run/evidence/`，然后 `qa.py record --run-dir ... --input result.json`：

```json
{
  "case_id": "RG-AUTH-03",
  "check_id": "api",
  "mode": "api",
  "result": "PASS",
  "action": "实际执行的操作",
  "observed": "实际观察到的结果",
  "evidence": [{"type": "api", "path": "evidence/auth-03.json"}]
}
```

| 模式 | `check_id` | 通过所需证据类型 |
|---|---|---|
| `api` | `api` | `api` |
| `browser` | `browser` | `dom`、`screenshot` |
| `command` | `command` | `log` |
| `manual` | `manual` | `human_confirmation` |

- 结果：`PASS`、`FAIL`、`BLOCKED`、`ERROR`、`SKIPPED`、`NOT_RUN`。
- `FAIL`：至少一份证据；已确认的缺陷填 `issue_id`（如 `R-34`）。
- `BLOCKED`、`ERROR`、`SKIPPED`、`NOT_RUN`：必须写 `reason`。`BLOCKED` 还要填 `blocker_kind`：`capability`、`environment`、`fixture`、`credential`、`approval`。
- `ERROR` 是测试本身出错，不是产品缺陷。
- 模式必须和计划一致，不能用接口结果顶替页面义务。
- **检查项带外部依赖时，`PASS` 必须填 `backend`：`real` 或 `stub`。**

## 汇总

```bash
python3 <skill>/scripts/qa.py report --run-dir target/qa/runs/r2
python3 <skill>/scripts/qa.py report --run-dir target/qa/runs/r2 --strict
```

`--strict` 退出码：`0` 全部有效通过；`1` 有 `FAIL` 或 `ERROR`；`2` 未完成、版本不符或未核实、有覆盖缺口、有替身通过、run 目录有敏感文件。不带 `--strict` 时退出码 0 不代表测试通过。

案例要算完成，需要：所有检查最新结果都是 `PASS`、版本有效、之前没失败过、依赖是真实服务（故障注入类除外）。失败后重试通过的不会自动算完成，修复后要新开复测 run。

`report.md` 末尾的**回填表**用来写回回归清单，结果分为 `PASS`、`PASS（替身）`、`部分`、`FAIL`、`BLOCKED`、`未执行`，并列出合并用例。**新一轮写到新的结果列或小节**，不覆盖历史结果。

`report` 还会扫描 run 目录，发现 `.env`、`.pem`、`.key` 这类文件就告警。

## 续跑

`resume` 先读事件、`context.json` 和现场状态，源码变了就新建 plan 和 run。`status` 只运行 `report`，不重放操作。
