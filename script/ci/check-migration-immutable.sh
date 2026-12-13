#!/usr/bin/env bash
# 禁止修改（含删除、重命名）已有的 Flyway 版本脚本 **/db/migration/V*.sql。
# 用法：script/ci/check-migration-immutable.sh <基准提交或引用>
# 比较 <基准>...HEAD（三点：从合并基点算起），有输出即失败。目前仓库里没有迁移脚本时自然通过。
set -euo pipefail

base="${1:?用法: $0 <base-ref>}"

changed="$(git diff --diff-filter=MDR --name-only "${base}...HEAD" -- '**/db/migration/V*.sql')"
if [ -n "$changed" ]; then
  echo "错误：以下已有的 Flyway 版本脚本被修改、删除或重命名，已发布的 V 脚本不可变，请改为新增更高版本的脚本：" >&2
  echo "$changed" >&2
  exit 1
fi
echo "通过：${base}...HEAD 之间没有改动已有的 V 脚本"
