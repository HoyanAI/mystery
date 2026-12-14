#!/usr/bin/env bash
# 与平台无关的 CI 入口（D-07 修订：不依赖 GitHub）。本机直接运行；接入其他 CI 平台时只需调用本脚本。
# 用法：script/ci/ci.sh [--skip-net] <子命令> [参数]
#   backend                 打包 + dev/prod 两个 profile 的单测
#   scan                    后端运行时依赖漏洞扫描（OSV，需外网）
#   web                     web 安装、测试、构建、audit（audit 需外网）
#   user-ui                 user-ui 安装、构建、audit（audit 需外网）
#   migration-guard [基准]  禁止修改已有的 Flyway V 脚本；基准默认依次取 next、origin/next、main、origin/main
#   flyway-it <env文件>     Flyway 空库集成测试，只能连接 mystery_it
#   all [--with-it <env文件>]  依次执行上面除 flyway-it 外的全部子命令，失败继续，最后汇总
# --skip-net：跳过需要外网的步骤（scan、两个前端的 audit）。
# 兼容 bash 3.2（macOS 自带）。报告输出到 target/ci/。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$ROOT/target/ci"
SKIP_NET=0

log() { printf '\n==> %s\n' "$*"; }
die() { echo "ci: $*" >&2; exit 2; }

need() {
  command -v "$1" >/dev/null 2>&1 || die "缺少 $1：$2"
}

check_java() {
  need java "需要 JDK 21"
  local v
  v="$(java -version 2>&1 | sed -nE 's/.*version "([0-9]+).*/\1/p' | head -1)"
  [ "$v" = "21" ] || die "需要 JDK 21，当前为 ${v:-未知}（设置 JAVA_HOME 指向 JDK 21）"
}

check_node() {
  need node "需要 Node 22"
  local v
  v="$(node -v | sed -E 's/^v([0-9]+).*/\1/')"
  [ "$v" = "22" ] || die "需要 Node 22，当前为 $(node -v)"
}

# pnpm 版本以 web/package.json 的 packageManager 为准
PNPM=""
resolve_pnpm() {
  local want
  want="$(sed -nE 's/.*"packageManager": *"pnpm@([^"]+)".*/\1/p' "$ROOT/web/package.json")"
  [ -n "$want" ] || die "web/package.json 没有 packageManager 字段"
  if command -v pnpm >/dev/null 2>&1 && [ "$(pnpm -v)" = "$want" ]; then
    PNPM="pnpm"
  elif command -v corepack >/dev/null 2>&1; then
    PNPM="corepack pnpm"
  else
    die "需要 pnpm $want（或者用 corepack：corepack enable）"
  fi
}

cmd_backend() {
  check_java
  cd "$ROOT"
  log "backend: 打包（跳过测试）"
  ./mvnw -B -DskipTests package -P dev
  # 根 pom 默认 skipTests=true，surefire 按激活 profile 的 @Tag 过滤（dev 跑 @Tag("dev")，prod 跑 @Tag("prod")），
  # 所以 dev、prod 各跑一次。
  # 排除 TagUnitTest、DemoUnitTest：它们是 @SpringBootTest，需要 PostgreSQL 和 Redis。
  # 依赖外部库的测试自带 @EnabledIfEnvironmentVariable，没有环境变量会自动跳过。
  local p
  for p in dev prod; do
    log "backend: 单测（tag $p）"
    ./mvnw -B -fae -DskipTests=false -P "$p" '-Dtest=!TagUnitTest,!DemoUnitTest' \
      -Dsurefire.failIfNoSpecifiedTests=false test
  done
}

cmd_scan() {
  if [ "$SKIP_NET" = 1 ]; then log "scan: --skip-net，跳过"; return 0; fi
  check_java
  need python3 "需要 python3"
  cd "$ROOT"
  mkdir -p "$OUT"
  log "scan: 解析运行时依赖"
  ./mvnw -B -q -DskipTests -pl sparkone-admin -am compile dependency:list \
    -DincludeScope=runtime -DoutputFile="$OUT/deps-runtime.txt"
  log "scan: OSV 扫描（已接受的风险见 script/security/osv-allowlist.txt）"
  python3 -I script/security/osv_scan.py "$OUT/deps-runtime.txt" --fail-on HIGH \
    --allowlist script/security/osv-allowlist.txt --json "$OUT/osv.json"
}

cmd_web() {
  check_node
  resolve_pnpm
  cd "$ROOT/web"
  log "web: 安装（frozen-lockfile）"
  $PNPM install --frozen-lockfile
  log "web: 测试"
  $PNPM test
  log "web: 构建"
  $PNPM build:prod
  if [ "$SKIP_NET" = 1 ]; then log "web: --skip-net，跳过 audit"; return 0; fi
  # R-08：echarts 有一条已接受的中危，所以只在高危及以上失败
  log "web: audit"
  $PNPM audit --prod --audit-level high
}

cmd_user_ui() {
  check_node
  need npm "需要 npm"
  cd "$ROOT/user-ui"
  log "user-ui: 安装（npm ci）"
  npm ci
  log "user-ui: 测试（Node 自带测试运行器，没有 test 脚本时跳过）"
  npm test --if-present
  log "user-ui: 构建"
  npm run build
  if [ "$SKIP_NET" = 1 ]; then log "user-ui: --skip-net，跳过 audit"; return 0; fi
  log "user-ui: audit"
  npm audit --omit=dev --audit-level=high
}

cmd_migration_guard() {
  cd "$ROOT"
  local base="${1:-}" c
  if [ -z "$base" ]; then
    for c in next origin/next main origin/main; do
      if git rev-parse --verify -q "$c^{commit}" >/dev/null && git merge-base HEAD "$c" >/dev/null 2>&1; then
        base="$c"; break
      fi
    done
    [ -n "$base" ] || { echo "ci: 找不到可比较的基准（next/main），请显式传入：$0 migration-guard <基准>" >&2; return 1; }
  fi
  log "migration-guard: 基准 $base"
  script/ci/check-migration-immutable.sh "$base"
}

cmd_flyway_it() {
  local env_file="${1:-}"
  [ -n "$env_file" ] || die "用法：$0 flyway-it <env文件>（env 文件指向 mystery_it 专用库）"
  [ -f "$env_file" ] || die "env 文件不存在：$env_file"
  cd "$ROOT"
  check_java
  log "flyway-it: 清空专用库并执行集成测试"
  local db report
  db="$(unset DB_URL; set -a; source "$env_file"; set +a; printf '%s' "${DB_URL:-}" | sed -E 's#^jdbc:postgresql://[^/]+/([^?]*).*#\1#')"
  [ "$db" = mystery_it ] || die "flyway-it 只能连接 mystery_it，当前是 '${db:-空}'"
  script/local/init-db.sh "$env_file"
  ( unset DB_URL DB_NAME DB_USERNAME DB_PASSWORD
    set -a; source "$env_file"; set +a
    ./mvnw -B -P it verify -pl sparkone-admin -am )
  # 测试用 @Enabled 限定库名，这里确认它确实执行了，而不是被跳过
  report="sparkone-admin/target/surefire-reports/org.dromara.flyway.FlywayBaselineTest.txt"
  grep -q 'Tests run: [1-9].*Skipped: 0' "$report" 2>/dev/null || die "FlywayBaselineTest 没有实际执行，见 $report"
}

cmd_all() {
  local it_env=""
  if [ "${1:-}" = "--with-it" ]; then
    it_env="${2:-}"
    [ -n "$it_env" ] || die "用法：$0 all --with-it <env文件>"
  fi
  local steps="backend scan web user-ui migration-guard" s rc failed="" passed=""
  local net_flag=""
  [ "$SKIP_NET" = 1 ] && net_flag="--skip-net"
  [ -n "$it_env" ] && steps="$steps flyway-it"
  mkdir -p "$OUT"
  for s in $steps; do
    # 每一步作为独立进程运行（在 if 条件里 set -e 会失效），失败不影响后续步骤；输出同时写入 target/ci/<步骤>.log
    set +e
    if [ "$s" = flyway-it ]; then
      bash "$0" $net_flag "$s" "$it_env" 2>&1 | tee "$OUT/$s.log"
    else
      bash "$0" $net_flag "$s" 2>&1 | tee "$OUT/$s.log"
    fi
    rc=${PIPESTATUS[0]}
    set -e
    if [ "$rc" = 0 ]; then passed="$passed $s"; else failed="$failed $s"; fi
  done
  printf '\n==== CI 汇总 ====\n通过：%s\n失败：%s\n日志：%s/\n' "${passed:- 无}" "${failed:- 无}" "$OUT"
  [ -z "$failed" ]
}

run_one() {
  local s="$1"; shift
  case "$s" in
    backend) cmd_backend ;;
    scan) cmd_scan ;;
    web) cmd_web ;;
    user-ui) cmd_user_ui ;;
    migration-guard) cmd_migration_guard "$@" ;;
    flyway-it) cmd_flyway_it "$@" ;;
    *) die "未知子命令：$s" ;;
  esac
}

usage() { sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'; exit 2; }

[ "${1:-}" = "--skip-net" ] && { SKIP_NET=1; shift; }
[ $# -ge 1 ] || usage
cmd="$1"; shift
case "$cmd" in
  all) cmd_all "$@" ;;
  -h|--help|help) usage ;;
  *) run_one "$cmd" "$@" ;;
esac
