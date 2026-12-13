#!/usr/bin/env bash
# 本地启动 sparkone-admin（dev profile），数据源/Redis 通过命令行属性覆盖，不改仓库配置。
# 用法：script/local/start-admin.sh <env文件> [额外 spring 参数...]
#   env 文件需导出 DB_URL / DB_USERNAME / DB_PASSWORD；可选 REDIS_PORT（默认 6380）。
#   前置：本地 Redis 已启动并设置口令（dev 配置总会发送 AUTH，空口令覆盖无效）：
#     redis-server --port 6380 --bind 127.0.0.1 --save '' --appendonly no --daemonize yes --dir <scratch>
#     redis-cli -p 6380 config set requirepass localredis      # 与 REDIS_PASSWORD 默认值一致
#   且已 ./mvnw -B -DskipTests package -P dev。
set -euo pipefail
ENV_FILE="$1"; shift
set -a; source "$ENV_FILE"; set +a
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
JAR="$(ls "$ROOT"/sparkone-admin/target/sparkone-admin*.jar | head -1)"
exec java -jar "$JAR" \
  --spring.profiles.active=dev \
  --spring.datasource.dynamic.datasource.master.url="$DB_URL" \
  --spring.datasource.dynamic.datasource.master.username="$DB_USERNAME" \
  --spring.datasource.dynamic.datasource.master.password="$DB_PASSWORD" \
  --spring.data.redis.host=127.0.0.1 \
  --spring.data.redis.port="${REDIS_PORT:-6380}" \
  --spring.data.redis.password="${REDIS_PASSWORD:-localredis}" \
  --captcha.enable=false \
  --mail.enabled=false \
  "$@"
