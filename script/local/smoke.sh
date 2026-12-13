#!/usr/bin/env bash
# API 冒烟（T0.3）。前置：start-admin.sh 已启动，且 sys_tenant 中存在第二个租户。
# 用法：script/local/smoke.sh [base_url] [clientId] [second_tenant_id]
# 默认账号为 RuoYi-Vue-Plus 基线数据（admin / admin123，租户 000000）。
B="${1:-http://127.0.0.1:8084}"
CID="${2:-e5cd7e4891bf95d1d19206ce24a7b32e}"
T2="${3:-}"

show() { python3 -c 'import sys,json
d=json.load(sys.stdin)
print(d.get("code"), d.get("msg"), "total=",d.get("total"), [r.get("userName") for r in d.get("rows",[])])'; }

echo "[1] tenant list (X-Tenant-Code: root)"
curl -s -m 10 "$B/auth/tenant/list" -H 'X-Tenant-Code: root' | cut -c1-200; echo

TOKEN=$(curl -s -m 10 -X POST "$B/auth/login" -H 'Content-Type: application/json' \
  -d "{\"clientId\":\"$CID\",\"grantType\":\"password\",\"tenantId\":\"000000\",\"username\":\"admin\",\"password\":\"admin123\"}" \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)["data"]["access_token"])')
echo "[2] login admin: token length=${#TOKEN}"
H="Authorization: Bearer $TOKEN"

echo "[3] getInfo"
curl -s -m 10 "$B/system/user/getInfo" -H "$H" -H "clientid: $CID" | python3 -c 'import sys,json;d=json.load(sys.stdin);print(d["code"], d["data"]["user"]["userName"], d["data"]["roles"], len(d["data"]["permissions"]),"perms")'

echo "[4] getRouters"
curl -s -m 10 "$B/system/menu/getRouters" -H "$H" -H "clientid: $CID" | python3 -c 'import sys,json;d=json.load(sys.stdin);print(d["code"], [r.get("name") for r in d["data"]])'

echo "[5] user list default tenant"
curl -s -m 10 "$B/system/user/list?pageNum=1&pageSize=20" -H "$H" -H "clientid: $CID" | show

if [ -n "$T2" ]; then
  echo "[6] user list with X-Tenant-Dynamic: $T2"
  curl -s -m 10 "$B/system/user/list?pageNum=1&pageSize=20" -H "$H" -H "clientid: $CID" -H "X-Tenant-Dynamic: $T2" | show
fi
