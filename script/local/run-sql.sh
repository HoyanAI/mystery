#!/usr/bin/env bash
# 用法：script/local/run-sql.sh <env文件> [SqlRunner 参数...]
# env 文件需导出 DB_URL / DB_USERNAME / DB_PASSWORD（不要放进仓库）。
set -euo pipefail
ENV_FILE="$1"; shift
# 先清掉从父进程继承的连接变量，确保只用 env 文件里的值（防止误连其他库）
unset DB_URL DB_NAME DB_USERNAME DB_PASSWORD
set -a; source "$ENV_FILE"; set +a
: "${DB_URL:?env 文件没有导出 DB_URL（注意 URL 里的 & 要加引号）}"
JAR="${PGJDBC_JAR:-$(ls -t "$HOME"/.m2/repository/org/postgresql/postgresql/*/postgresql-*.jar | grep -v sources | head -1)}"
exec java -cp "$JAR" "$(dirname "$0")/SqlRunner.java" "$@"
