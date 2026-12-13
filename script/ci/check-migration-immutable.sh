#!/usr/bin/env bash
# 检查 Flyway 版本脚本 **/db/migration/V*.sql：
#   1. 禁止修改（含删除、重命名）已有脚本。比较 <基准>...HEAD（三点：从合并基点算起）。
#   2. 新增脚本的命名必须是 V{yyyyMMdd}.{开发者编号2位}{序号2位}__说明.sql（CODE_RULES.md 第 3 节）。
#   3. 新增脚本的版本号必须大于 <基准> 上已有的最大版本号。生产环境 out-of-order 为 false，乱序会导致上线失败。
# 用法：script/ci/check-migration-immutable.sh <基准提交或引用>
set -euo pipefail

base="${1:?用法: $0 <base-ref>}"

changed="$(git diff --diff-filter=MDR --name-only "${base}...HEAD" -- '**/db/migration/V*.sql')"
if [ -n "$changed" ]; then
  echo "错误：以下已有的 Flyway 版本脚本被修改、删除或重命名，已发布的 V 脚本不可变，请改为新增更高版本的脚本：" >&2
  echo "$changed" >&2
  exit 1
fi

added="$(git diff --diff-filter=A --name-only "${base}...HEAD" -- '**/db/migration/V*.sql')"
existing="$(git ls-tree -r --name-only "$base" | grep -E '/db/migration/V[^/]*\.sql$' || true)"
if [ -n "$added" ]; then
  ADDED="$added" EXISTING="$existing" python3 - <<'PY'
import os, re, sys

def version(path):
    name = os.path.basename(path)
    m = re.match(r'^V([0-9._]+)__', name)
    return m.group(1) if m else None

def key(v):
    # 与 Flyway 一致：下划线等同于点，按段当整数比较
    return [int(x) for x in v.replace('_', '.').split('.')]

added = [p for p in os.environ['ADDED'].split('\n') if p]
existing = [p for p in os.environ['EXISTING'].split('\n') if p]
errors = []
for p in added:
    if not re.match(r'^V\d{8}\.\d{4}__[^/]+\.sql$', os.path.basename(p)):
        errors.append(f'命名不符合 V{{yyyyMMdd}}.{{开发者编号2位}}{{序号2位}}__说明.sql：{p}')
base_versions = [version(p) for p in existing if version(p)]
if base_versions:
    top = max(base_versions, key=key)
    for p in added:
        v = version(p)
        if v and key(v) <= key(top):
            errors.append(f'版本号 {v} 不大于基准分支上的最大版本号 {top}，请给未合入的脚本改名：{p}')
seen = {}
for p in added:
    v = version(p)
    if v is None:
        continue
    k = tuple(key(v))
    if k in seen:
        errors.append(f'版本号重复（Flyway 视为同一版本）：{seen[k]} 与 {p}')
    seen[k] = p
if errors:
    print('错误：新增的 Flyway 脚本不符合要求：', file=sys.stderr)
    for e in errors:
        print('  ' + e, file=sys.stderr)
    sys.exit(1)
PY
fi
echo "通过：${base}...HEAD 之间没有改动已有的 V 脚本，新增脚本命名和版本号符合要求"
