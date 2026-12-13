#!/usr/bin/env bash
# 探测各管理端 /list 接口是否因缺表/缺列报错（用于发现 SQL 脚本与实体的漂移）。
# 用法：script/local/probe-lists.sh [base_url] [clientId]
B="${1:-http://127.0.0.1:8084}"
CID="${2:-e5cd7e4891bf95d1d19206ce24a7b32e}"
TOKEN=$(curl -s -m 10 -X POST "$B/auth/login" -H 'Content-Type: application/json' \
  -d "{\"clientId\":\"$CID\",\"grantType\":\"password\",\"tenantId\":\"000000\",\"username\":\"admin\",\"password\":\"admin123\"}" \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)["data"]["access_token"])')
for p in /system/user /system/role /system/dept /system/post /system/tenant /system/tenant/package \
  /system/config /system/dict/type /system/notice /system/client /monitor/operlog /monitor/logininfor; do
  R=$(curl -s -m 15 "$B$p/list?pageNum=1&pageSize=5" -H "Authorization: Bearer $TOKEN" -H "clientid: $CID" | cut -c1-160)
  echo "$p/list => $R"
done
