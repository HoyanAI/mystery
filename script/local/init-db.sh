#!/usr/bin/env bash
# 清空本地专用库的 public schema。之后启动应用，Flyway 会从 V1 开始重建。
# 用法：script/local/init-db.sh <env文件>
#   env 文件需导出 DB_URL / DB_USERNAME / DB_PASSWORD，且指向专用库（会 DROP SCHEMA public CASCADE！）。
set -euo pipefail
ENV_FILE="$1"
# 安全闸：只允许重建 mystery_it / mystery_it_<后缀> 这类专用库；
# 其他库名需要显式设置 ALLOW_DROP_DB=<库名>。连接变量只取自 env 文件，不用继承的环境。
TARGET_DB="$(unset DB_URL; set -a; source "$ENV_FILE"; set +a; printf '%s' "${DB_URL:-}" | sed -E 's#^jdbc:postgresql://[^/]+/([^?]*).*#\1#')"
if [ -z "$TARGET_DB" ]; then
  echo "init-db: env 文件里的 DB_URL 为空或无法解析，拒绝执行（检查 URL 里的 & 是否加了引号）" >&2; exit 2
fi
if ! [[ "$TARGET_DB" =~ ^mystery_it(_[a-z0-9]+)?$ ]] && [ "${ALLOW_DROP_DB:-}" != "$TARGET_DB" ]; then
  echo "init-db: 目标库 '$TARGET_DB' 不是 mystery_it[_xxx] 专用库，拒绝 DROP SCHEMA。确需重建请设置 ALLOW_DROP_DB=$TARGET_DB" >&2; exit 2
fi
echo "init-db: 将清空库 $TARGET_DB（DROP SCHEMA public CASCADE）"
cd "$(dirname "$0")/../.."
script/local/run-sql.sh "$ENV_FILE" script/local/patches/reset_schema.sql
