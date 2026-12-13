#!/usr/bin/env bash
# 可选：安装 git pre-push hook，推送前执行 migration-guard 和 backend（git push --no-verify 可跳过）。
# 用法：script/ci/install-hooks.sh        安装
#       script/ci/install-hooks.sh --remove  卸载
set -euo pipefail
cd "$(dirname "$0")/../.."
hook="$(git rev-parse --git-path hooks)/pre-push"
if [ "${1:-}" = "--remove" ]; then
  rm -f "$hook"; echo "已删除 $hook"; exit 0
fi
if [ -e "$hook" ] && ! grep -q 'script/ci/ci.sh' "$hook"; then
  echo "已存在其他 pre-push hook：$hook，未覆盖" >&2; exit 1
fi
cat > "$hook" <<'HOOK'
#!/usr/bin/env bash
# 由 script/ci/install-hooks.sh 安装
set -e
root="$(git rev-parse --show-toplevel)"
"$root/script/ci/ci.sh" migration-guard
"$root/script/ci/ci.sh" backend
HOOK
chmod +x "$hook"
echo "已安装 $hook"
